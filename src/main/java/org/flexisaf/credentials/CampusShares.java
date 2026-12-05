package org.flexisaf.credentials;

import java.net.URI;
import java.time.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Holder-owned share policy and one-time bearer disclosure. Used by wallet and certificate endpoints. */
@Service
@Profile("private")
class CampusShares {
    record Policy(String purpose,boolean grade,boolean reference,int days,int views) {
        static Policy read(JsonNode input) {
            String purpose=CampusInput.text(input,"purpose",1,24);
            if (!Set.of("EMPLOYMENT","GRAD_ADMISSIONS","PUBLIC_PORTFOLIO").contains(purpose)
                    || !input.path("showGrade").isBoolean() || !input.path("showReference").isBoolean())
                throw CredentialFailure.invalidRequest();
            boolean grade=input.get("showGrade").asBoolean(),reference=input.get("showReference").asBoolean();
            if (!purpose.equals("GRAD_ADMISSIONS") && (grade||reference)) throw CredentialFailure.invalidRequest();
            return new Policy(purpose,grade,reference,number(input,"expiresInDays",365),number(input,"maxViews",10000));
        }
        private static int number(JsonNode body,String field,int max) {
            JsonNode v=body.path(field);
            if (!v.isIntegralNumber() || !v.canConvertToInt() || v.intValue()<1 || v.intValue()>max) throw CredentialFailure.invalidRequest();
            return v.intValue();
        }
    }
    record Created(UUID id,String verificationUrl,String serial,OffsetDateTime expiresAt) {}
    private final JdbcTemplate jdbc;
    private final CampusSignatures keys;
    private final String origin;
    CampusShares(JdbcTemplate jdbc,CampusSignatures keys,@Value("${CAMPUS_PUBLIC_ORIGIN:http://127.0.0.1:8080}") URI origin) {
        this.jdbc=jdbc;this.keys=keys;
        if (origin.getHost()==null || origin.getRawUserInfo()!=null || origin.getRawFragment()!=null ||
                origin.getRawQuery()!=null || !Set.of("","/").contains(origin.getPath()) ||
                !("https".equals(origin.getScheme()) || ("http".equals(origin.getScheme()) &&
                Set.of("127.0.0.1","localhost").contains(origin.getHost()))))
            throw new IllegalStateException("Configure a trusted verifier origin");
        this.origin=origin.toString().replaceAll("/$","");
    }
    Map<String,String> owned(UUID holder,UUID award) {
        var rows=jdbc.query("""
            SELECT a.* FROM campus_awards a JOIN campus_enrollments e USING(institution,enrollment_ref)
            WHERE a.id=? AND e.holder_id=?
            """,(r,n)->CampusAward.verified(r,keys),award,holder);
        if (rows.isEmpty()) throw CampusState.unavailable();
        return rows.getFirst();
    }
    @Transactional
    public Created create(UUID holder,UUID award,Policy policy) {
        owned(holder,award);
        UUID share=UUID.randomUUID();
        String raw=CampusTokens.opaque();
        OffsetDateTime expiry=OffsetDateTime.now(ZoneOffset.UTC).plusDays(policy.days());
        jdbc.update("""
            INSERT INTO campus_shares(id,award_id,holder,digest,purpose,show_grade,show_reference,expires_at,max_views)
            VALUES(?,?,?,?,?,?,?,?,?)
            """,share,award,holder,CampusTokens.digest(raw),policy.purpose(),policy.grade(),policy.reference(),expiry,policy.views());
        return new Created(share,origin+"/check.html#"+raw,CertificateSerial.forAward(award),expiry);
    }
    List<Map<String,Object>> list(UUID holder,UUID award) {
        owned(holder,award);
        return jdbc.queryForList("SELECT id,purpose,expires_at,max_views,views,withdrawn FROM campus_shares WHERE holder=? AND award_id=? ORDER BY expires_at DESC,id LIMIT 100",
            holder,award);
    }
    @Transactional
    public void withdraw(UUID holder,UUID id) {
        if (jdbc.update("UPDATE campus_shares SET withdrawn=true WHERE id=? AND holder=?",id,holder)!=1) throw CampusState.unavailable();
    }
}
