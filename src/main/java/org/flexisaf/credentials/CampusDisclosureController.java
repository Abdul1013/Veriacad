package org.flexisaf.credentials;

import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Holder-approved sharing, withdrawals and printable certificates on the private service. */
@RestController
@Profile("private")
@RequestMapping("/api/v1/wallet")
@PreAuthorize("hasRole('STUDENT')")
class CampusDisclosureController {
    private final CampusShares shares;
    private final JdbcTemplate jdbc;
    CampusDisclosureController(CampusShares shares,JdbcTemplate jdbc){this.shares=shares;this.jdbc=jdbc;}
    private CampusShares.Policy policy(HttpServletRequest req) {
        return CampusShares.Policy.read(CampusInput.fields(req,"purpose","showGrade","showReference","expiresInDays","maxViews"));
    }
    @PostMapping("/awards/{id}/shares")
    @ResponseStatus(HttpStatus.CREATED)
    public CampusShares.Created create(@PathVariable String id,HttpServletRequest req) {
        return shares.create(CampusIdentity.current().id(),CredentialRequest.uuid(id),policy(req));
    }
    @GetMapping("/awards/{id}/shares")
    public List<Map<String,Object>> list(@PathVariable String id) {
        return shares.list(CampusIdentity.current().id(),CredentialRequest.uuid(id));
    }
    @PostMapping("/shares/{id}/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void withdraw(@PathVariable String id){shares.withdraw(CampusIdentity.current().id(),CredentialRequest.uuid(id));}
    @PostMapping("/awards/{id}/certificate")
    @Transactional
    public ResponseEntity<byte[]> certificate(@PathVariable String id,HttpServletRequest req) {
        UUID holder=CampusIdentity.current().id(),award=CredentialRequest.uuid(id);
        var created=shares.create(holder,award,policy(req));
        var claims=shares.owned(holder,award);
        String name=jdbc.queryForObject("SELECT name FROM campus_institutions WHERE code=?",String.class,claims.get("institution"));
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename=\""+created.serial()+".pdf\"")
            .header("X-Share-Id",created.id().toString()).contentType(MediaType.APPLICATION_PDF)
            .body(CertificateDocument.render(claims,created,name));
    }
}
