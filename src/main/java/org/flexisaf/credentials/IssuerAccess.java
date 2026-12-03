package org.flexisaf.credentials;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Enforces issuer, registrar and operator tokens for CredentialController using fixed-size digests. */
@org.springframework.context.annotation.Profile("private")
@Component
class IssuerAccess {
    enum Role { ISSUER, REGISTRAR, AUDITOR, OPERATOR, REVIEWER_A, REVIEWER_B }

    private final Map<Role, byte[]> tokenDigests = new EnumMap<>(Role.class);

    IssuerAccess(@Value("${ISSUER_TOKEN}") String issuerToken,
                 @Value("${REGISTRAR_TOKEN}") String registrarToken,
                 @Value("${AUDITOR_TOKEN}") String auditorToken,
                 @Value("${OPERATOR_TOKEN}") String operatorToken,
                 @Value("${REVIEWER_A_TOKEN}") String reviewerA, @Value("${REVIEWER_B_TOKEN}") String reviewerB) {
        if (java.util.Set.of(issuerToken,registrarToken,operatorToken,reviewerA,reviewerB,auditorToken).size()!=6)
            throw new IllegalArgumentException("Role credentials must be distinct.");
        tokenDigests.put(Role.REVIEWER_A,configuredDigest(reviewerA));
        tokenDigests.put(Role.REVIEWER_B,configuredDigest(reviewerB));
        tokenDigests.put(Role.AUDITOR, configuredDigest(auditorToken));
        tokenDigests.put(Role.ISSUER, configuredDigest(issuerToken));
        tokenDigests.put(Role.REGISTRAR, configuredDigest(registrarToken));
        tokenDigests.put(Role.OPERATOR, configuredDigest(operatorToken));
    }

    String reviewer(String authorization) {
        Role role = identify(authorization);
        if (role==Role.REVIEWER_A) return "reviewer-a";
        if (role==Role.REVIEWER_B) return "reviewer-b";
        throw new CredentialFailure(HttpStatus.UNAUTHORIZED,"reviewer_required");
    }

    void requireIssuer(String authorization) {
        requireRole(authorization, Role.ISSUER);
    }

    void requireAuditor(String authorization) {
        requireRole(authorization, Role.AUDITOR);
    }

    void requireRegistrar(String authorization) {
        requireRole(authorization, Role.REGISTRAR);
    }

    void requireOperator(String authorization) {
        requireRole(authorization, Role.OPERATOR);
    }

    private void requireRole(String authorization, Role expectedRole) {
        if (identify(authorization) != expectedRole) {
            throw new CredentialFailure(HttpStatus.UNAUTHORIZED, "role_authentication_required");
        }
    }

    private Role identify(String authorization) {
        if (authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        byte[] suppliedDigest = digest(authorization.substring(7));
        Role matchedRole = null;
        for (Map.Entry<Role, byte[]> candidate : tokenDigests.entrySet()) {
            if (MessageDigest.isEqual(candidate.getValue(), suppliedDigest)) {
                matchedRole = candidate.getKey();
            }
        }
        return matchedRole;
    }

    private static byte[] configuredDigest(String token) {
        if (token == null || !token.matches("[!-~]{32,256}")) {
            throw new IllegalStateException("Configure each role token as 32 to 256 visible ASCII characters.");
        }
        return digest(token);
    }

    private static byte[] digest(String value) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException("SHA-256 unavailable", unavailable);
        }
    }
}
