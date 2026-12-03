package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Institution-scoped registrar batch endpoints, authenticated by the campus security chain. */
@RestController
@Profile("private")
@RequestMapping("/api/v1/registrar/batches")
@PreAuthorize("hasRole('REGISTRAR')")
class CohortController {
    private final CohortBatches batches;
    CohortController(CohortBatches batches) {this.batches=batches;}
    @PostMapping
    public ResponseEntity<JsonNode> submit(HttpServletRequest request) {
        var key=CredentialRequest.uuid(request.getHeader("Idempotency-Key"));
        var outcome=batches.submit(CampusIdentity.current(),key,CohortUpload.read(request));
        return ResponseEntity.status(outcome.created()?201:200).body(outcome.report());
    }
    @GetMapping("/{id}")
    public JsonNode report(@PathVariable String id) {
        return batches.report(CampusIdentity.current(),CredentialRequest.uuid(id));
    }
}
