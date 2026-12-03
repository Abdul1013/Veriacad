package org.flexisaf.credentials;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Private read-only auditor routes. Uses one consistent query per proof or download. */
@RestController
@Profile("private")
@RequestMapping("/api/auditor")
class AuditorController {
    private final AuditorLedger ledger;
    private final IssuerAccess access;
    AuditorController(AuditorLedger ledger, IssuerAccess access) {
        this.ledger = ledger;
        this.access = access;
    }

    @GetMapping("/chain/verify")
    AuditorLedger.Proof verify(@RequestHeader(value="Authorization", defaultValue="") String auth) {
        access.requireAuditor(auth);
        return ledger.verify(ledger.snapshot());
    }

    @GetMapping("/events/export")
    ResponseEntity<?> export(@RequestHeader(value="Authorization", defaultValue="") String auth,
                             @RequestParam(defaultValue="json") String format) {
        access.requireAuditor(auth);
        if (!List.of("json","csv").contains(format)) throw CredentialFailure.invalidRequest();
        var events = ledger.snapshot();
        var proof = ledger.verify(events);
        var response = ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"audit-events." + format + "\"")
            .header("X-Audit-Verified", Boolean.toString(proof.verified()))
            .header("X-Audit-Sequence", Long.toString(proof.sequence()))
            .header("X-Audit-Hash", proof.hash());
        if (format.equals("json"))
            return response.header("Content-Type","application/json").body(Map.of("events",events,"proof",proof));
        StringBuilder csv = new StringBuilder("sequence_no,previous_hash,institution,actor,event_type,entity,recorded_us,detail,event_hash\r\n");
        for (var event : events) {
            var fields = new ArrayList<>(event.fields());
            fields.add(event.event_hash());
            csv.append(String.join(",", fields.stream().map(value -> "\"" + value.replace("\"","\"\"") + "\"").toList())).append("\r\n");
        }
        return response.header("Content-Type","text/csv;charset=UTF-8").body(csv.toString());
    }
}
