package org.flexisaf.credentials;

import java.time.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.flexisaf.credentials.CredentialAnomalyDetector.*;

/** Scheduled event consumer. Checkpoints, case links and completion share one fenced transaction. */
@Component
@Profile("worker")
@EnableScheduling
class InvestigationWorker {
    record Batch(UUID run,long generation,List<VerificationEvent> events) {}
    record Bucket(String alias,Instant start) {}
    private final JdbcTemplate jdbc;
    private final WorkerControl control;
    private final TransactionTemplate transaction;
    private final CredentialAnomalyDetector detector=new CredentialAnomalyDetector();

    InvestigationWorker(JdbcTemplate jdbc,WorkerControl control,PlatformTransactionManager manager) {
        this.jdbc=jdbc;this.control=control;this.transaction=new TransactionTemplate(manager);
        transaction.setTimeout(8);
    }

    private Batch activeBatch;

    @Scheduled(fixedDelayString="${worker.interval-ms:1000}",initialDelayString="${worker.initial-delay-ms:1000}")
    public void tick() {
        // Claim and evaluate on successive scheduler turns so each durable run has an observable active stage.
        if (activeBatch == null) {
            activeBatch=transaction.execute(status -> claim());
            return;
        }
        Batch batch=activeBatch;
        activeBatch=null;
        try {
            var candidates=plan(batch);
            transaction.executeWithoutResult(status -> complete(batch,candidates));
        } catch (RuntimeException failure) {
            transaction.executeWithoutResult(status -> {
                if (!current(batch)) return;
                for (var event:batch.events()) jdbc.update(
                    "UPDATE verification_events SET attempts=attempts+1 WHERE event_id=?",UUID.fromString(event.eventId()));
                finish(batch,"FAILED","Bounded retry after processing failure",0);
            });
        }
    }

    Batch claim() {
        var state=control.lockedState();
        if (!state.enabled()) return null;
        jdbc.update("""
            UPDATE worker_runs SET stage='ABANDONED',reason='Lease expired; events eligible for replay',finished_at=CURRENT_TIMESTAMP
            WHERE finished_at IS NULL AND started_at < ?
            """,OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        if (jdbc.queryForObject("SELECT COUNT(*) FROM worker_runs WHERE finished_at IS NULL",Integer.class)>0) return null;
        var events=jdbc.query("""
            SELECT event_id,alias,outcome,occurred_at FROM verification_events
            WHERE processed=FALSE AND attempts<3 ORDER BY occurred_at,event_id LIMIT 128
            """,this::read);
        if (events.isEmpty()) return null;
        Batch batch=new Batch(UUID.randomUUID(),state.generation(),events);
        jdbc.update("""
            INSERT INTO worker_runs(id,generation,stage,reason,event_count) VALUES(?,?,'EVALUATING','Evaluate distinct revoked checks',?)
            """,batch.run(),batch.generation(),events.size());
        for (var event:events) jdbc.update("INSERT INTO run_receipts(run_id,event_id) VALUES(?,?)",
            batch.run(),UUID.fromString(event.eventId()));
        return batch;
    }

    List<ReviewCandidate> plan(Batch batch) {
        List<VerificationEvent> inputs=new ArrayList<>(batch.events());
        Set<Bucket> buckets=new HashSet<>();
        for (var event:batch.events()) {
            if (!event.result().equals("REVOKED")) continue;
            long seconds=event.occurredAt().getEpochSecond();
            var bucket=new Bucket(event.credentialAlias(),Instant.ofEpochSecond(Math.floorDiv(seconds,600)*600));
            if (!buckets.add(bucket)) continue;
            if (!control.state().equals(new WorkerControl.State(true,batch.generation()))) return List.of();
            // Four prior events can cross the threshold; five preserve already-open cases on later batches.
            inputs.addAll(jdbc.query("""
                SELECT event_id,alias,outcome,occurred_at FROM verification_events
                WHERE processed=TRUE AND alias=? AND outcome='REVOKED' AND occurred_at>=? AND occurred_at<?
                ORDER BY occurred_at,event_id LIMIT 5
                """,this::read,UUID.fromString(bucket.alias()),bucket.start().atOffset(ZoneOffset.UTC),
                bucket.start().plusSeconds(600).atOffset(ZoneOffset.UTC)));
        }
        return detector.evaluate(inputs);
    }

    void complete(Batch batch,List<ReviewCandidate> candidates) {
        if (!current(batch)) return;
        for (var candidate:candidates) {
            UUID caseId = persist(candidate);
            jdbc.update("INSERT INTO run_cases(run_id,case_id) VALUES(?,?)",batch.run(),caseId);
        }
        for (var event:batch.events()) jdbc.update("UPDATE verification_events SET processed=TRUE WHERE event_id=?",
            UUID.fromString(event.eventId()));
        finish(batch,"COMPLETED",candidates.isEmpty()?"No qualifying verification pattern":"Evidence linked for assigned review",candidates.size());
    }

    private UUID persist(ReviewCandidate candidate) {
        UUID alias=UUID.fromString(candidate.credentialAlias());
        var start=candidate.windowStart().atOffset(ZoneOffset.UTC);
        var cases=jdbc.queryForList("SELECT id FROM investigation_cases WHERE alias=? AND window_start=? AND rule_version=?",
            UUID.class,alias,start,candidate.ruleVersion());
        UUID id=cases.isEmpty()?UUID.randomUUID():cases.get(0);
        if (cases.isEmpty()) jdbc.update("INSERT INTO investigation_cases(id,alias,window_start,rule_version) VALUES(?,?,?,?)",
            id,alias,start,candidate.ruleVersion());
        for (var evidence:candidate.evidenceIds()) {
            UUID event=UUID.fromString(evidence);
            jdbc.update("""
                INSERT INTO case_evidence(case_id,event_id) SELECT ?,?
                WHERE NOT EXISTS (SELECT 1 FROM case_evidence WHERE case_id=? AND event_id=?)
                """,id,event,id,event);
        }
        return id;
    }

    private VerificationEvent read(java.sql.ResultSet row,int index) throws java.sql.SQLException {
        return new VerificationEvent(row.getString(1),row.getString(2),row.getString(3),row.getTimestamp(4).toInstant());
    }
    private boolean current(Batch batch) {
        var state=control.lockedState();
        return state.enabled() && state.generation()==batch.generation() &&
            jdbc.queryForObject("SELECT COUNT(*) FROM worker_runs WHERE id=? AND finished_at IS NULL",Integer.class,batch.run())==1;
    }
    private void finish(Batch batch,String stage,String reason,int cases) {
        jdbc.update("UPDATE worker_runs SET stage=?,reason=?,case_count=?,finished_at=CURRENT_TIMESTAMP WHERE id=?",
            stage,reason,cases,batch.run());
    }
}
