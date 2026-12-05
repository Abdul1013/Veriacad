package org.flexisaf.credentials;

import java.sql.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Checks signed award and lifecycle, consumes scoped views atomically, and emits redacted worker receipts. */
@RestController
@Profile("public")
@RequestMapping("/api/v1/public/verify")
class CampusPublicVerification {
    private final JdbcTemplate jdbc;
    private final CampusSignatures keys;
    CampusPublicVerification(JdbcTemplate jdbc,CampusSignatures keys){this.jdbc=jdbc;this.keys=keys;}
    record Result(UUID alias,Map<String,Object> output) {}
    @PostMapping("/serial")
    @Transactional
    public Map<String,Object> serial(HttpServletRequest request) {
        JsonNode body=CampusInput.fields(request,"serial");
        UUID id=CertificateSerial.parse(CampusInput.text(body,"serial",1,64));
        return receipt(jdbc.query("SELECT * FROM campus_serial_check(?)",(r,n)->check(r,false),id));
    }
    @PostMapping("/share")
    @Transactional
    public Map<String,Object> share(HttpServletRequest request) {
        JsonNode body=CampusInput.fields(request,"token");
        if (!body.path("token").isTextual() || !body.get("token").asText().matches("[A-Za-z0-9_-]{43}"))
            throw CampusState.unavailable();
        return receipt(jdbc.query("SELECT (v.record).*,v.purpose,v.show_grade,v.show_reference FROM campus_share_check(?) v",
            (r,n)->check(r,true),CampusTokens.digest(body.get("token").asText())));
    }
    private Result check(ResultSet r,boolean scoped) throws SQLException {
        var claims=CampusAward.verified(r,keys);
        UUID id=UUID.fromString(claims.get("id"));
        String key=claims.get("kid"),status=r.getString("status"),time=r.getString("decision_time");
        String code=r.getString("reason_code"),statement=r.getString("public_reason");
        if (!keys.verify(key,CampusState.assertion(id,key,status,time,code,statement),r.getString("state_signature")))
            throw CampusState.tampered();
        Map<String,Object> response=new LinkedHashMap<>();
        response.put("status",status);
        if (scoped) {
            response.put("serial",CertificateSerial.forAward(id));
            response.put("purpose",r.getString("purpose"));
            for(String field:List.of("institution","studentName","degreeLevel","fieldOfStudy","awardDate"))
                response.put(field,claims.get(field));
            if ("GRAD_ADMISSIONS".equals(r.getString("purpose"))) {
                if (r.getBoolean("show_grade")) response.put("grade",claims.get("grade"));
                if (r.getBoolean("show_reference")) response.put("enrollmentReference",claims.get("enrollmentReference"));
            }
            if (status.equals("REVOKED")) {
                response.put("revokedAt",time);response.put("reasonCode",code);response.put("publicReason",statement);
            }
        }
        return new Result(r.getObject("alias",UUID.class),response);
    }
    private Map<String,Object> receipt(List<Result> rows) {
        if(rows.isEmpty()) throw CampusState.unavailable();
        Result result=rows.getFirst();
        jdbc.update("INSERT INTO verification_events(event_id,alias,outcome) VALUES(?,?,?)",
            UUID.randomUUID(),result.alias(),result.output().get("status").equals("ACTIVE")?"VALID":"REVOKED");
        return result.output();
    }
}
