package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.erdtman.jcs.JsonCanonicalizer;
import java.security.*;
import java.security.spec.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Binds canonical campus claims to an institution-specific trusted Ed25519 key. */
@Component
@Profile({"private","public"})
class CampusSignatures {
    private static final ObjectMapper JSON=new ObjectMapper();
    private final Map<String,PrivateKey> signing=new HashMap<>();
    private final Map<String,PublicKey> verification=new HashMap<>();
    CampusSignatures(org.springframework.core.env.Environment environment,@Value("${CAMPUS_SIGNING_KEYS:}") String secrets,
                     @Value("${CAMPUS_VERIFY_KEYS}") String publicKeys) throws GeneralSecurityException {
        var factory=KeyFactory.getInstance("Ed25519");
        for(var entry:registry(publicKeys).entrySet())
            verification.put(entry.getKey(),factory.generatePublic(new X509EncodedKeySpec(entry.getValue())));
        if (environment.matchesProfiles("private") != !secrets.isBlank()) throw new IllegalStateException("Campus signing keys belong on the private listener");
        if (secrets.isBlank()) return;
        for(var entry:registry(secrets).entrySet()) {
            signing.put(entry.getKey(),factory.generatePrivate(new PKCS8EncodedKeySpec(entry.getValue())));
            var sample=Map.of("startup","check");
            if (!verify(entry.getKey(),sample,sign(entry.getKey(),sample)))
                throw new IllegalStateException("Campus key pair mismatch");
        }
    }
    private Map<String,byte[]> registry(String text) {
        var keys=new HashMap<String,byte[]>();
        for(String entry:text.split(";")) {
            String[] pair=entry.split("=",2);
            if (pair.length!=2 || !pair[0].matches("[A-Z]{2,16}[.]v[0-9]+") ||
                keys.putIfAbsent(pair[0],Base64.getDecoder().decode(pair[1]))!=null)
                throw new IllegalArgumentException("Invalid campus key registry");
        }
        return keys;
    }
    static byte[] canonical(Map<String,String> claims) {
        try { return new JsonCanonicalizer(JSON.writeValueAsString(claims)).getEncodedUTF8(); }
        catch (java.io.IOException failure) { throw CredentialFailure.invalidRequest(); }
    }
    String activeKey(String institution) {
        return signing.keySet().stream().filter(id->id.startsWith(institution+".v"))
            .max(Comparator.comparingInt(id->Integer.parseInt(id.substring(id.lastIndexOf(".v")+2))))
            .orElseThrow(()->new IllegalStateException("No active campus signing key is configured."));
    }
    String sign(String keyId,Map<String,String> claims) {
        try {
            Signature signer=Signature.getInstance("Ed25519");
            signer.initSign(signing.get(keyId)); signer.update(canonical(claims));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign());
        } catch (GeneralSecurityException failure) { throw new IllegalStateException("Institution signer unavailable",failure); }
    }
    boolean verify(String keyId,Map<String,String> claims,String signature) {
        try {
            Signature verifier=Signature.getInstance("Ed25519");
            verifier.initVerify(verification.get(keyId)); verifier.update(canonical(claims));
            return verifier.verify(Base64.getUrlDecoder().decode(signature));
        } catch (GeneralSecurityException | IllegalArgumentException failure) { return false; }
    }
}
