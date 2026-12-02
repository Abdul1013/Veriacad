package org.flexisaf.credentials;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Verifies signed claim binding and key-id rejection for CredentialSigner. */
class CredentialSignerTest {
    @Test
    void signatureBindsAllClaimsAndRequiresTrustedKeyId() throws Exception {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        CredentialSigner signer = new CredentialSigner("issuer-v1", pair.getPrivate(), Map.of("issuer-v1", pair.getPublic()));
        Instant issuedAt = Instant.parse("2026-12-01T08:00:00.123456Z");
        String signature = signer.signCredential("credential-id", "Demo School", "Amina Okafor",
                "Backend Engineering", issuedAt);

        assertTrue(signer.verifyCredential("credential-id", "Demo School", "Amina Okafor",
                "Backend Engineering", issuedAt, "issuer-v1", signature));
        assertFalse(signer.verifyCredential("credential-id", "Demo School", "Changed Name",
                "Backend Engineering", issuedAt, "issuer-v1", signature));
        assertFalse(signer.verifyCredential("credential-id", "Demo School", "Amina Okafor",
                "Backend Engineering", issuedAt, "unknown-key", signature));
        assertFalse(signer.verifyCredential("credential-id", "Demo School", "Amina Okafor",
                "Backend Engineering", issuedAt, "issuer-v2", signature));
    }

    @Test
    void retiredPublicKeyContinuesToVerifyAnOlderAwardAfterRotation() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("Ed25519");
        KeyPair retired = generator.generateKeyPair();
        KeyPair active = generator.generateKeyPair();
        Instant issuedAt = Instant.parse("2026-12-01T08:00:00Z");
        CredentialSigner oldSigner = new CredentialSigner("issuer-v1", retired.getPrivate(), Map.of(
                "issuer-v1", retired.getPublic()));
        String oldSignature = oldSigner.signCredential("credential-id", "Demo School", "Amina Okafor",
                "Backend Engineering", issuedAt);
        Map<String, java.security.PublicKey> retainedKeys = new HashMap<>();
        retainedKeys.put("issuer-v1", retired.getPublic());
        retainedKeys.put("issuer-v2", active.getPublic());
        CredentialSigner rotatedSigner = new CredentialSigner("issuer-v2", active.getPrivate(), retainedKeys);

        assertTrue(rotatedSigner.verifyCredential("credential-id", "Demo School", "Amina Okafor",
                "Backend Engineering", issuedAt, "issuer-v1", oldSignature));
    }
}
