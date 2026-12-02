package org.flexisaf.credentials;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

/** Private reviewer endpoints backed by assignment checks and access logging in ReviewLedger. */
@RestController
@Profile("private")
@RequestMapping("/api/reviews")
class ReviewController {
    private final IssuerAccess access;
    private final ReviewLedger ledger;
    ReviewController(IssuerAccess access, ReviewLedger ledger) { this.access=access;this.ledger=ledger; }

    @GetMapping
    List<Map<String,Object>> list(@RequestHeader(value="Authorization",defaultValue="") String auth) {
        return ledger.list(access.reviewer(auth));
    }
    @GetMapping("/{id}")
    Map<String,Object> detail(@PathVariable String id,@RequestHeader(value="Authorization",defaultValue="") String auth) {
        return ledger.read(CredentialRequest.uuid(id),access.reviewer(auth));
    }
    @PostMapping("/cases/{id}/disposition")
    Map<String,String> dispose(@PathVariable String id,HttpServletRequest request) {
        String reviewer=access.reviewer(request.getHeader("Authorization"));
        var body=CredentialRequest.readObject(request);
        if (body==null || !body.isObject() || body.size()!=1 || !body.path("disposition").isTextual())
            throw CredentialFailure.invalidRequest();
        String value=body.get("disposition").textValue();
        ledger.dispose(CredentialRequest.uuid(id),reviewer,value);
        return Map.of("disposition",value);
    }
}
