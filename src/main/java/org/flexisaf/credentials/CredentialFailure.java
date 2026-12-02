package org.flexisaf.credentials;

import org.springframework.http.HttpStatus;

/** Carries public error codes from request, authorization and business checks to CredentialErrors. */
class CredentialFailure extends RuntimeException {
    private final HttpStatus status;

    CredentialFailure(HttpStatus status, String code) {
        super(code);
        this.status = status;
    }

    HttpStatus status() {
        return status;
    }

    static CredentialFailure invalidRequest() {
        return new CredentialFailure(HttpStatus.BAD_REQUEST, "invalid_request");
    }
}
