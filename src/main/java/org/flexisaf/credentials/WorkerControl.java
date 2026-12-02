package org.flexisaf.credentials;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Serializes operator changes and worker commits through a dedicated database lock row. */
@Service
@Profile({"worker","private"})
class WorkerControl {
    record State(boolean enabled,long generation) {}
    private final JdbcTemplate jdbc;
    WorkerControl(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    State lockedState() {
        jdbc.queryForObject("SELECT id FROM worker_fence WHERE id=1 FOR UPDATE",Integer.class);
        return state();
    }
    State state() {
        return jdbc.queryForObject("SELECT enabled,generation FROM worker_control WHERE id=1",
            (r,n)->new State(r.getBoolean(1),r.getLong(2)));
    }
    @Transactional
    public State setEnabled(boolean enabled) {
        var current=lockedState();
        if (current.enabled()==enabled) return current;
        jdbc.update("UPDATE worker_control SET enabled=?,generation=generation+1 WHERE id=1",enabled);
        if (!enabled) jdbc.update("""
            UPDATE worker_runs SET stage='CANCELLED',reason='Operator stop acknowledged',finished_at=CURRENT_TIMESTAMP
            WHERE finished_at IS NULL
            """);
        return state();
    }
    Map<String,Object> trace(UUID run) {
        var runs=jdbc.queryForList("SELECT * FROM worker_runs WHERE id=?",run);
        if (runs.isEmpty()) throw new CredentialFailure(org.springframework.http.HttpStatus.NOT_FOUND,"unknown_run");
        return Map.of("run",runs.get(0),"receipts",jdbc.queryForList("""
            SELECT e.event_id,e.alias,e.outcome,e.occurred_at FROM run_receipts rr JOIN verification_events e ON e.event_id=rr.event_id
            WHERE rr.run_id=? ORDER BY e.occurred_at,e.event_id
            """,run),"caseIds",jdbc.queryForList("SELECT case_id FROM run_cases WHERE run_id=? ORDER BY case_id",UUID.class,run));
    }
    Map<String,Object> monitor() {
        return Map.of("control",state(),"runs",jdbc.queryForList("""
            SELECT id,generation,stage,reason,event_count,case_count,started_at,finished_at
            FROM worker_runs ORDER BY started_at DESC LIMIT 40
            """),"queued",jdbc.queryForObject("SELECT COUNT(*) FROM verification_events WHERE processed=FALSE AND attempts<3",Long.class),
            "quarantined",jdbc.queryForObject("SELECT COUNT(*) FROM verification_events WHERE processed=FALSE AND attempts>=3",Long.class));
    }
}
