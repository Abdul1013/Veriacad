package org.flexisaf.credentials;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Persists revocation explanations and audits each assigned review. Used by credential and review APIs. */
@Service
@Profile("private")
class ReviewLedger {
    private final JdbcTemplate jdbc;
    ReviewLedger(JdbcTemplate jdbc) { this.jdbc=jdbc; }

    void assign(UUID id, RevocationReason reason) {
        jdbc.update("""
            INSERT INTO review_items(credential_id,alias,assigned_to,registrar,reason_code,rationale)
            SELECT id,alias,?,'registrar-demo',?,? FROM credentials WHERE id=?
            """, reason.reviewer(),reason.code(),reason.rationale(),id);
    }

    void requireMatchingReason(UUID id, RevocationReason reason) {
        Integer matches = jdbc.queryForObject("SELECT COUNT(*) FROM review_items WHERE credential_id=? AND reason_code=? AND rationale=? AND assigned_to=?",
            Integer.class,id,reason.code(),reason.rationale(),reason.reviewer());
        if (matches!=1) throw new CredentialFailure(HttpStatus.CONFLICT,"revocation_decision_conflict");
    }

    List<Map<String,Object>> list(String reviewer) {
        return jdbc.queryForList("SELECT credential_id,decided_at FROM review_items WHERE assigned_to=? ORDER BY decided_at DESC LIMIT 100",reviewer);
    }

    @Transactional
    public Map<String,Object> read(UUID id,String reviewer) {
        var decisions = jdbc.queryForList("""
            SELECT credential_id,registrar,reason_code,rationale,decided_at FROM review_items
            WHERE credential_id=? AND assigned_to=?
            """,id,reviewer);
        if (decisions.isEmpty()) throw hidden();
        audit(id,reviewer,"READ_DECISION");
        var cases = jdbc.queryForList("""
            SELECT c.id,c.window_start,c.rule_version,c.disposition,
            (SELECT COUNT(*) FROM case_evidence e WHERE e.case_id=c.id) AS event_count
            FROM investigation_cases c JOIN review_items r ON r.alias=c.alias
            WHERE r.credential_id=? AND r.assigned_to=? ORDER BY c.window_start DESC LIMIT 100
            """,id,reviewer);
        for(var item:cases) item.put("evidence",jdbc.queryForList(
            "SELECT event_id FROM case_evidence WHERE case_id=? ORDER BY event_id LIMIT 32", UUID.class,item.get("id")));
        return Map.of("decision",decisions.get(0),"investigations",cases);
    }

    @Transactional
    public void dispose(UUID caseId,String reviewer,String value) {
        if (!Set.of("BENIGN","FOLLOW_UP").contains(value)) throw CredentialFailure.invalidRequest();
        var ids = jdbc.queryForList("""
            SELECT r.credential_id FROM review_items r JOIN investigation_cases c ON r.alias=c.alias
            WHERE c.id=? AND r.assigned_to=?
            """,UUID.class,caseId,reviewer);
        if (ids.isEmpty()) throw hidden();
        jdbc.update("UPDATE investigation_cases SET disposition=? WHERE id=?",value,caseId);
        audit(ids.get(0),reviewer,"DISPOSITION_"+value);
    }

    private void audit(UUID id,String reviewer,String action) {
        jdbc.update("INSERT INTO review_access(credential_id,reviewer,action) VALUES(?,?,?)",id,reviewer,action);
    }
    private CredentialFailure hidden() { return new CredentialFailure(HttpStatus.NOT_FOUND,"review_not_found"); }
}
