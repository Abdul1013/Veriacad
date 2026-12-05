package org.flexisaf.credentials;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Records the registrar's confirmed public/private decision and authorizes only its assigned reviewer. */
@RestController
@Profile("private")
class CampusDecisionController {
    private final CampusState lifecycle;
    private final JdbcTemplate jdbc;
    private final IssuerAccess access;
    CampusDecisionController(CampusState lifecycle,JdbcTemplate jdbc,IssuerAccess access){
        this.lifecycle=lifecycle;this.jdbc=jdbc;this.access=access;
    }
    @PreAuthorize("hasRole('REGISTRAR')")
    @PostMapping("/api/v1/registrar/awards/{id}/revoke")
    public Map<String,String> revoke(@PathVariable String id,HttpServletRequest req) {
        var body=CampusInput.fields(req,"reasonCode","publicReason","internalNotes","reviewer","confirmPublicStatement");
        String code=CampusInput.text(body,"reasonCode",1,40),reviewer=CampusInput.text(body,"reviewer",1,40);
        if (!body.path("confirmPublicStatement").isBoolean() || !body.get("confirmPublicStatement").asBoolean()
                || !Set.of("ISSUANCE_ERROR","FRAUDULENT_ADMISSION","ACADEMIC_MISCONDUCT","AWARD_REPLACED").contains(code)
                || !Set.of("reviewer-a","reviewer-b").contains(reviewer)) throw CredentialFailure.invalidRequest();
        lifecycle.revoke(CredentialRequest.uuid(id),CampusIdentity.current(),code,CampusInput.text(body,"publicReason",8,200),
            CampusInput.text(body,"internalNotes",8,320),reviewer);
        return Map.of("status","REVOKED");
    }
    @GetMapping("/api/reviews/campus")
    List<UUID> assigned(HttpServletRequest req){
        return jdbc.queryForList("SELECT award_id FROM campus_decisions WHERE reviewer=? ORDER BY award_id LIMIT 100",
            UUID.class,access.reviewer(req.getHeader("Authorization")));
    }
    @GetMapping("/api/reviews/campus/{id}")
    @Transactional
    public Map<String,Object> detail(@PathVariable String id,HttpServletRequest req) {
        String reviewer=access.reviewer(req.getHeader("Authorization"));
        UUID award=CredentialRequest.uuid(id);
        var decisions=jdbc.queryForList("""
            SELECT d.award_id,d.registrar,d.internal_notes,s.reason_code,s.public_reason,s.decision_time
            FROM campus_decisions d JOIN campus_states s USING(award_id) WHERE d.award_id=? AND d.reviewer=?
            """,award,reviewer);
        if (decisions.isEmpty()) throw CampusState.unavailable();
        jdbc.update("INSERT INTO campus_review_reads(award_id,reviewer) VALUES(?,?)",award,reviewer);
        var cases=jdbc.queryForList("""
            SELECT c.id,c.disposition,c.rule_version,c.window_start,
              (SELECT count(*) FROM case_evidence e WHERE e.case_id=c.id) AS evidence_count
            FROM campus_states s JOIN investigation_cases c ON c.alias=s.alias WHERE s.award_id=? ORDER BY c.window_start DESC LIMIT 100
            """,award);
        return Map.of("decision",decisions.getFirst(),"investigations",cases);
    }
    @PostMapping("/api/reviews/campus/{id}/cases/{caseId}/disposition")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disposition(@PathVariable String id,@PathVariable String caseId,HttpServletRequest req) {
        String reviewer=access.reviewer(req.getHeader("Authorization"));
        String value=CampusInput.text(CampusInput.fields(req,"disposition"),"disposition",1,24);
        if (!Set.of("BENIGN","FOLLOW_UP").contains(value)) throw CredentialFailure.invalidRequest();
        if (jdbc.update("""
            UPDATE investigation_cases c SET disposition=? FROM campus_states s JOIN campus_decisions d USING(award_id)
            WHERE c.id=? AND c.alias=s.alias AND s.award_id=? AND d.reviewer=?
            """,value,CredentialRequest.uuid(caseId),CredentialRequest.uuid(id),reviewer)!=1) throw CampusState.unavailable();
    }
}
