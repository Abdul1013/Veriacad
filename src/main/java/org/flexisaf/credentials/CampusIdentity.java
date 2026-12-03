package org.flexisaf.credentials;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;

/** Validated account identity carried by the private campus API's access token. */
record CampusIdentity(UUID id, String role, String institution) {
    static CampusIdentity current() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CampusIdentity account) return account;
        throw unauthorized();
    }
    static CredentialFailure unauthorized() {
        return new CredentialFailure(HttpStatus.UNAUTHORIZED,"campus_authentication_required");
    }
}
