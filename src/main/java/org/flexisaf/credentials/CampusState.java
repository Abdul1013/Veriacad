package org.flexisaf.credentials;

import java.time.Instant;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Binds each campus decision to its award and school, keeping internal notes outside public verification. */
@Service
@Profile("private")
class CampusState {
    private final JdbcTemplate jdbc;
    private final CampusSignatures keys;
    CampusState(JdbcTemplate jdbc,CampusSignatures keys) {this.jdbc=jdbc;this.keys=keys;}
    static Map<String,String> assertion(UUID id,String key,String status,String time,String code,String statement) {
        return Map.of("type","campus-status-1","id",id.toString(),"kid",key,"status",status,
            "revokedAt",time,"reasonCode",code,"publicReason",statement);
    }
    void active(UUID id,String key) {
        String signature=keys.sign(key,assertion(id,key,"ACTIVE","","",""));
        jdbc.update("INSERT INTO campus_states(award_id,status,signature) VALUES(?,'ACTIVE',?)",id,signature);
    }
    @Transactional
    public void backfill() {
        // Only the migration can enqueue pre-lifecycle awards. Never re-sign missing arbitrary rows on startup.
        for(UUID id:jdbc.queryForList("SELECT award_id FROM campus_state_backfill ORDER BY award_id FOR UPDATE",UUID.class)) {
            var claims=jdbc.queryForObject("SELECT * FROM campus_awards WHERE id=?",(r,n)->CampusAward.verified(r,keys),id);
            active(id,claims.get("kid"));
            jdbc.update("DELETE FROM campus_state_backfill WHERE award_id=?",id);
        }
    }
    @Transactional
    public void revoke(UUID id,CampusIdentity registrar,String code,String statement,String notes,String reviewer) {
        var awards=jdbc.query("""
            SELECT a.*,s.status,s.decision_time,s.reason_code,s.public_reason,s.signature AS state_signature
            FROM campus_awards a JOIN campus_states s ON s.award_id=a.id WHERE a.id=? AND a.institution=? FOR UPDATE OF s
            """,(r,n)->{
                var claims=CampusAward.verified(r,keys);
                String status=r.getString("status");
                if (!keys.verify(claims.get("kid"),assertion(id,claims.get("kid"),status,r.getString("decision_time"),
                        r.getString("reason_code"),r.getString("public_reason")),r.getString("state_signature"))) throw tampered();
                return Map.of("kid",claims.get("kid"),"status",status);
            },id,registrar.institution());
        if (awards.isEmpty()) throw unavailable();
        if (awards.getFirst().get("status").equals("REVOKED")) {
            int match=jdbc.queryForObject("""
                SELECT count(*) FROM campus_decisions d JOIN campus_states s USING(award_id) WHERE d.award_id=?
                AND registrar=? AND reviewer=? AND internal_notes=? AND reason_code=? AND public_reason=?
                """,Integer.class,id,registrar.id(),reviewer,notes,code,statement);
            if (match!=1) throw new CredentialFailure(HttpStatus.CONFLICT,"decision_conflict");
            return;
        }
        String key=awards.getFirst().get("kid"),time=Instant.now().toString();
        String signature=keys.sign(key,assertion(id,key,"REVOKED",time,code,statement));
        jdbc.update("UPDATE campus_states SET status='REVOKED',decision_time=?,reason_code=?,public_reason=?,signature=? WHERE award_id=?",
            time,code,statement,signature,id);
        jdbc.update("INSERT INTO campus_decisions VALUES(?,?,?,?)",id,registrar.id(),reviewer,notes);
    }
    static CredentialFailure unavailable(){return new CredentialFailure(HttpStatus.NOT_FOUND,"unavailable");}
    static CredentialFailure tampered(){return new CredentialFailure(HttpStatus.CONFLICT,"TAMPER_DETECTED");}
}
