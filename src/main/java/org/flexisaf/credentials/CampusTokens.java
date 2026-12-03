package org.flexisaf.credentials;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.*;
import java.security.*;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Issues typed, audience-bound JWTs and generates opaque tokens for session and claim services. */
@Component
@Profile("private")
class CampusTokens {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ISSUER = "vericred-campus";
    private static final String AUDIENCE = "private-campus-api";
    private final byte[] key;
    CampusTokens(@Value("${CAMPUS_SESSION_SECRET}") String secret) {
        if (!secret.matches("[0-9a-f]{64}")) throw new IllegalStateException("Configure CAMPUS_SESSION_SECRET");
        key = HexFormat.of().parseHex(secret);
    }

    String issue(CampusIdentity account) {
        Instant now = Instant.now();
        var claims = new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject(account.id().toString())
            .jwtID(UUID.randomUUID().toString()).claim("role",account.role()).claim("institution",account.institution())
            .issueTime(Date.from(now)).expirationTime(Date.from(now.plusSeconds(900))).build();
        var jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256).type(new JOSEObjectType("at+jwt")).build(),claims);
        try {
            jwt.sign(new MACSigner(key));
            return jwt.serialize();
        } catch (JOSEException failure) { throw new IllegalStateException(failure); }
    }

    CampusIdentity verify(String header) {
        if (header == null || !header.startsWith("Bearer ") || header.length() > 2048) throw CampusIdentity.unauthorized();
        try {
            var jwt = SignedJWT.parse(header.substring(7));
            var protectedHeader = jwt.getHeader();
            if (!JWSAlgorithm.HS256.equals(protectedHeader.getAlgorithm()) ||
                !new JOSEObjectType("at+jwt").equals(protectedHeader.getType()) || !jwt.verify(new MACVerifier(key)))
                throw CampusIdentity.unauthorized();
            var claims = jwt.getJWTClaimsSet();
            if (!ISSUER.equals(claims.getIssuer()) || !List.of(AUDIENCE).equals(claims.getAudience())
                    || !claims.getExpirationTime().after(new Date())) throw CampusIdentity.unauthorized();
            String role = claims.getStringClaim("role"), institution = claims.getStringClaim("institution");
            if (!Set.of("STUDENT","REGISTRAR").contains(role) || role.equals("REGISTRAR") != (institution != null))
                throw CampusIdentity.unauthorized();
            return new CampusIdentity(UUID.fromString(claims.getSubject()),role,institution);
        } catch (Exception failure) { throw CampusIdentity.unauthorized(); }
    }

    static String opaque() {
        byte[] token = new byte[32];
        RANDOM.nextBytes(token);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(token);
    }
    static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException failure) { throw new IllegalStateException(failure); }
    }
}
