package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.core.JsonParser;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Instant;
import java.util.*;

/** Compact JWS award and lifecycle assertions for issuance and public verification (RFC 7515/9864). */
final class CredentialSigner {
    static final String AWARD = "award+jws";
    static final String STATE = "credential-status+jws";
    private static final ObjectMapper JSON = new ObjectMapper().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    private static final Base64.Encoder URL = Base64.getUrlEncoder().withoutPadding();
    private final String activeKeyId;
    private final PrivateKey privateKey;
    private final Map<String, PublicKey> trusted;

    CredentialSigner(String activeKeyId, PrivateKey privateKey, Map<String, PublicKey> trusted) {
        this.activeKeyId = activeKeyId;
        this.privateKey = privateKey;
        this.trusted = Map.copyOf(trusted);
        if (trusted.isEmpty()) throw new IllegalArgumentException("Configure public verification keys.");
        if (privateKey != null) {
            var probe = Map.of("startup", "key-pair-check");
            if (!matches(sign(STATE, probe), STATE, activeKeyId, probe))
                throw new IllegalArgumentException("Signing key must match its trusted public key.");
        }
    }

    String activeKeyId() { return activeKeyId; }

    Map<String,String> trustedPublicKeys() {
        var result = new TreeMap<String,String>();
        trusted.forEach((id,key) -> result.put(id, Base64.getEncoder().encodeToString(key.getEncoded())));
        return result;
    }

    private Map<String,String> award(String id, String issuer, String name, String award, Instant time) {
        return Map.of("id",id,"issuer",issuer,"recipientName",name,"award",award,"issuedAt",time.toString());
    }

    String signCredential(String id, String issuer, String name, String award, Instant time) {
        return sign(AWARD, award(id,issuer,name,award,time));
    }

    boolean verifyCredential(String id,String issuer,String name,String award,Instant time,String kid,String token) {
        return matches(token, AWARD, kid, award(id,issuer,name,award,time));
    }

    String signLifecycle(String id, String status, Instant time) {
        return sign(STATE, Map.of("id",id,"status",status,"issuedAt",time.toString()));
    }

    boolean verifyLifecycle(String id,String status,Instant time,String kid,String token) {
        return matches(token,STATE,kid,Map.of("id",id,"status",status,"issuedAt",time.toString()));
    }

    private String sign(String type, Map<String,String> claims) {
        try {
            String header = URL.encodeToString(JSON.writeValueAsBytes(Map.of("alg","Ed25519","typ",type,"kid",activeKeyId)));
            String payload = URL.encodeToString(JSON.writeValueAsBytes(claims));
            String input = header + "." + payload;
            var signature = Signature.getInstance("Ed25519");
            signature.initSign(privateKey);
            signature.update(input.getBytes(StandardCharsets.US_ASCII));
            return input + "." + URL.encodeToString(signature.sign());
        } catch (Exception e) { throw new IllegalStateException("JWS signing unavailable",e); }
    }

    private boolean matches(String token,String type,String kid,Map<String,String> expected) {
        if (token == null || token.length() > 8192 || !trusted.containsKey(kid)) return false;
        try {
            String[] parts = token.split("\\.",-1);
            if (parts.length != 3) return false;
            JsonNode header = JSON.readTree(decode(parts[0]));
            if (!header.equals(JSON.valueToTree(Map.of("alg","Ed25519","typ",type,"kid",kid)))) return false;
            var signature = Signature.getInstance("Ed25519");
            signature.initVerify(trusted.get(kid));
            signature.update((parts[0]+"."+parts[1]).getBytes(StandardCharsets.US_ASCII));
            return signature.verify(decode(parts[2])) && JSON.readTree(decode(parts[1])).equals(JSON.valueToTree(expected));
        } catch (Exception invalid) { return false; }
    }

    private byte[] decode(String encoded) {
        byte[] bytes = Base64.getUrlDecoder().decode(encoded);
        if (!URL.encodeToString(bytes).equals(encoded)) throw new IllegalArgumentException("Invalid base64url");
        return bytes;
    }
}
