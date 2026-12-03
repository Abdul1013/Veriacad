package org.flexisaf.credentials;

import jakarta.servlet.http.HttpServletRequest;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Private registrar and student operations. Every storage query scopes by verified institution or holder. */
@RestController
@Profile("private")
@RequestMapping("/api/v1")
class CampusWalletController {
    private final CampusWallet wallet;
    CampusWalletController(CampusWallet wallet) { this.wallet=wallet; }

    @PreAuthorize("hasRole('REGISTRAR')")
    @PostMapping("/registrar/awards")
    public ResponseEntity<?> issue(HttpServletRequest request) {
        var body=CampusInput.fields(request,"degreeLevel","fieldOfStudy","awardDate","studentName","enrollmentReference","grade");
        var result=wallet.issue(CampusIdentity.current(),CampusAward.parse(body),CredentialRequest.uuid(request.getHeader("Idempotency-Key")));
        return ResponseEntity.status(result.created()?201:200).body(Map.of("id",result.id()));
    }
    @PreAuthorize("hasRole('REGISTRAR')")
    @PostMapping("/registrar/awards/{id}/claim-code")
    public Map<String,String> code(@PathVariable String id) {
        return Map.of("claimCode",wallet.rotateCode(CampusIdentity.current(),CredentialRequest.uuid(id)));
    }
    @PreAuthorize("hasRole('STUDENT')")
    @PostMapping("/wallet/claims")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void claim(HttpServletRequest request) {
        var body=CampusInput.fields(request,"claimCode");
        wallet.claim(CampusIdentity.current(),CampusInput.text(body,"claimCode",43,43));
    }
    @PreAuthorize("hasRole('STUDENT')")
    @GetMapping("/wallet")
    public CampusWallet.Page list(@RequestParam(required=false) String after) {
        return wallet.awards(CampusIdentity.current(),after==null?null:CredentialRequest.uuid(after));
    }
}
