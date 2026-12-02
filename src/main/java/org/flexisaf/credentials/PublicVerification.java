package org.flexisaf.credentials;

import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** Public-only API. Reads the signed status projection and appends a redacted verification receipt. */
@RestController
@Profile("public")
@RequestMapping("/api")
class PublicVerification {
    private final JdbcTemplate jdbc;
    private final CredentialSigner verifier;
    PublicVerification(JdbcTemplate jdbc, CredentialSigner verifier) { this.jdbc=jdbc; this.verifier=verifier; }

    @GetMapping("/trust-keys")
    Map<String,String> keys() { return verifier.trustedPublicKeys(); }

    record Result(UUID alias,String status) {}
    @GetMapping("/credentials/{id}/verification")
    @Transactional
    public Map<String,String> verify(@PathVariable String id) {
        UUID reference = CredentialRequest.uuid(id);
        var rows = jdbc.query("SELECT * FROM public_status WHERE id=?", (row,n) -> {
            String state = row.getString("lifecycle_status");
            boolean authentic = verifier.verifyLifecycle(reference.toString(), state,
                row.getTimestamp("issued_at").toInstant(),row.getString("lifecycle_key_id"),row.getString("lifecycle_signature"));
            return new Result(row.getObject("alias",UUID.class), authentic ? state : "UNVERIFIABLE");
        },reference);
        Result result = rows.isEmpty() ? new Result(UUID.randomUUID(),"UNVERIFIABLE") : rows.get(0);
        jdbc.update("INSERT INTO verification_events(event_id,alias,outcome) VALUES(?,?,?)",
            UUID.randomUUID(),result.alias(),result.status());
        return Map.of("status",result.status());
    }
}
