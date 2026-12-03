package org.flexisaf.credentials;

import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Converts expected API failures and unavailable database transactions to safe HTTP responses. */
@RestControllerAdvice
class CredentialErrors {
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<Map<String,String>> deniedRole() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error","campus_role_required"));
    }

    @ExceptionHandler(CredentialFailure.class)
    ResponseEntity<Map<String, String>> requestFailure(CredentialFailure failure) {
        var response = ResponseEntity.status(failure.status());
        if (failure.status() == HttpStatus.UNAUTHORIZED) {
            response.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"credential-issuer\"");
        }
        return response.body(Map.of("error", failure.getMessage()));
    }

    @ExceptionHandler({DataAccessException.class, TransactionException.class})
    ResponseEntity<Map<String, String>> unavailableStorage() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("error", "storage_unavailable"));
    }
}
