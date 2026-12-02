package org.flexisaf.credentials;

import java.security.*;
import java.security.spec.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;

/** Loads independently configured trusted keys; private signing material is forbidden in public mode. */
@Configuration
@Profile({"public","private"})
class CredentialSecurityConfig {
    @Bean
    CredentialSigner credentialSigner(org.springframework.core.env.Environment environment,
            @Value("${CREDENTIAL_KEY_ID:}") String active,
            @Value("${CREDENTIAL_PRIVATE_KEY:}") String secret,
            @Value("${CREDENTIAL_TRUSTED_PUBLIC_KEYS}") String registry) throws GeneralSecurityException {
        boolean signing = environment.matchesProfiles("private");
        if (signing != !secret.isBlank()) throw new IllegalStateException("Signing keys belong only in private mode.");
        var factory = KeyFactory.getInstance("Ed25519");
        var keys = new HashMap<String,PublicKey>();
        for (String entry : registry.split(";")) {
            var pair = entry.split("=",2);
            if (pair.length!=2 || !pair[0].matches("[a-zA-Z0-9_-]{1,64}") || keys.containsKey(pair[0]))
                throw new IllegalArgumentException("Invalid key registry.");
            keys.put(pair[0],factory.generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(pair[1]))));
        }
        return new CredentialSigner(active, signing ? factory.generatePrivate(
            new PKCS8EncodedKeySpec(Base64.getDecoder().decode(secret))) : null, keys);
    }
}
