package org.flexisaf.credentials;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.flexisaf.credentials.CredentialRepository.AuditEvent;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Exposes the credential HTTP API, delegating authorization, validation and state changes to their domain services. */
@org.springframework.context.annotation.Profile("private")
@RestController
@RequestMapping("/api")
class CredentialController {
    private final CredentialService service;
    private final IssuerAccess issuerAccess;

    CredentialController(CredentialService service, IssuerAccess issuerAccess) {
        this.service = service;
        this.issuerAccess = issuerAccess;
    }

    @PostMapping("/credentials")
    ResponseEntity<String> issue(HttpServletRequest request) {
        issuerAccess.requireIssuer(request.getHeader(HttpHeaders.AUTHORIZATION));
        UUID requestKey = CredentialRequest.uuid(request.getHeader("Idempotency-Key"));
        var result = service.issue(requestKey, CredentialRequest.readIssuance(request));
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"credential-" + result.id() + ".jws\"")
                .header("Content-Type","application/jose")
                .body(result.signedAward());
    }

    @PostMapping("/credentials/{id}/revocations")
    Map<String, String> revoke(@PathVariable("id") String id, HttpServletRequest request) {
        issuerAccess.requireRegistrar(request.getHeader(HttpHeaders.AUTHORIZATION));
        var reason = RevocationReason.parse(CredentialRequest.readObject(request));
        return Map.of("status", service.revoke(CredentialRequest.uuid(id), reason));
    }

    @GetMapping("/audit")
    Map<String, List<AuditEvent>> audit(HttpServletRequest request) {
        issuerAccess.requireRegistrar(request.getHeader(HttpHeaders.AUTHORIZATION));
        return Map.of("events", service.recentEvents());
    }

}
