package org.flexisaf.credentials;

import java.time.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Issues tenant-bound awards, rotates one-time codes and loads verified holder-owned credentials. */
@Service
@Profile("private")
class CampusWallet {
    record Issued(UUID id,boolean created) {}
    private final JdbcTemplate jdbc;
    private final CampusSignatures keys;
    private final CampusState state;
    CampusWallet(JdbcTemplate jdbc,CampusSignatures keys,CampusState state) {this.jdbc=jdbc; this.keys=keys;this.state=state;}

    @Transactional
    public Issued issue(CampusIdentity registrar,CampusAward input,UUID retryKey) {
        String institution=registrar.institution(), keyId=keys.activeKey(institution);
        String digest=CampusTokens.digest(new String(CampusSignatures.canonical(input.claims(retryKey,institution,keyId)),StandardCharsets.UTF_8));
        UUID id=UUID.randomUUID();
        var claims=input.claims(id,institution,keyId);
        jdbc.update("""
            INSERT INTO campus_enrollments(id,institution,enrollment_ref) VALUES(?,?,?)
            ON CONFLICT(institution,enrollment_ref) DO NOTHING
            """,UUID.randomUUID(),institution,input.enrollmentReference());
        int rows=jdbc.update("""
            INSERT INTO campus_awards(id,institution,registrar,request_key,request_hash,degree_level,field_of_study,
                award_date,student_name,enrollment_ref,grade,signature,key_id) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)
            ON CONFLICT(institution,request_key) DO NOTHING
            """,id,institution,registrar.id(),retryKey,digest,input.degreeLevel(),input.fieldOfStudy(),
            LocalDate.parse(input.awardDate()),input.studentName(),input.enrollmentReference(),input.grade(),keys.sign(keyId,claims),keyId);
        if (rows==1) {
            state.active(id,keyId);
            return new Issued(id,true);
        }
        return jdbc.queryForObject("SELECT * FROM campus_awards WHERE institution=? AND request_key=?",(r,n)->{
            if (!digest.equals(r.getString("request_hash"))) throw new CredentialFailure(HttpStatus.CONFLICT,"idempotency_conflict");
            CampusAward.verified(r,keys);
            return new Issued(r.getObject("id",UUID.class),false);
        },institution,retryKey);
    }
    @Transactional
    public String rotateCode(CampusIdentity registrar,UUID awardId) {
        String token=CampusTokens.opaque();
        int changed=jdbc.update("""
            UPDATE campus_enrollments e SET digest=?,expires_at=CURRENT_TIMESTAMP+INTERVAL '24 hours'
            FROM campus_awards a WHERE a.id=? AND a.institution=? AND a.institution=e.institution
            AND a.enrollment_ref=e.enrollment_ref AND e.holder_id IS NULL
            """,CampusTokens.digest(token),awardId,registrar.institution());
        if (changed!=1) throw hidden();
        return token;
    }
    @Transactional
    public void claim(CampusIdentity holder,String code) {
        int changed=jdbc.update("""
            UPDATE campus_enrollments SET holder_id=?,claimed_at=CURRENT_TIMESTAMP,digest=NULL,expires_at=NULL
            WHERE digest=? AND expires_at>CURRENT_TIMESTAMP AND holder_id IS NULL
            """,holder.id(),CampusTokens.digest(code));
        if (changed!=1) throw hidden();
    }
    record Page(List<Map<String,String>> awards,String nextCursor) {}
    Page awards(CampusIdentity holder,UUID after) {
        var records=jdbc.query("""
            SELECT a.* FROM campus_awards a JOIN campus_enrollments e USING(institution,enrollment_ref)
            WHERE e.holder_id=? AND (CAST(? AS UUID) IS NULL OR a.id>?) ORDER BY a.id LIMIT 101
            """,(r,n)->CampusAward.verified(r,keys),holder.id(),after,after);
        boolean more=records.size()>100;
        return new Page(more?List.copyOf(records.subList(0,100)):records,more?records.get(99).get("id"):null);
    }
    private CredentialFailure hidden() {return new CredentialFailure(HttpStatus.NOT_FOUND,"enrollment_unavailable");}
}
