package org.flexisaf.credentials;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

/** Reads bounded input for CredentialController using Jackson and the synthetic award catalog. */
final class CredentialRequest {
    private static final int MAX_ISSUANCE_BYTES = 1024;
    private static final Set<String> AWARDS = Set.of("Backend Engineering", "Cybersecurity Fundamentals", "Data Analysis");
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private CredentialRequest() {}

    record Issuance(String recipientReference, String award) {}

    static UUID uuid(String value) {
        try {
            if (value != null) {
                UUID parsed = UUID.fromString(value);
                if (parsed.toString().equalsIgnoreCase(value)) {
                    return parsed;
                }
            }
        } catch (IllegalArgumentException malformed) {
            throw CredentialFailure.invalidRequest();
        }
        throw CredentialFailure.invalidRequest();
    }

    static Issuance readIssuance(HttpServletRequest request) {
        JsonNode object = readObject(request);
        if (object == null || !object.isObject() || object.size() != 2
                || !object.path("recipientReference").isTextual() || !object.path("award").isTextual()) {
            throw CredentialFailure.invalidRequest();
        }
        String recipientReference = object.get("recipientReference").textValue();
        String award = object.get("award").textValue();
        if (!recipientReference.matches("[A-Z0-9-]{4,32}") || !AWARDS.contains(award)) {
            throw CredentialFailure.invalidRequest();
        }
        return new Issuance(recipientReference, award);
    }

    static JsonNode readObject(HttpServletRequest request) {
        String contentType = request.getContentType();
        if (contentType == null || !contentType.split(";", 2)[0].trim().equalsIgnoreCase(MediaType.APPLICATION_JSON_VALUE)) {
            throw new CredentialFailure(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "json_required");
        }
        try {
            byte[] body = request.getInputStream().readNBytes(MAX_ISSUANCE_BYTES + 1);
            if (body.length > MAX_ISSUANCE_BYTES) {
                throw new CredentialFailure(HttpStatus.PAYLOAD_TOO_LARGE, "request_too_large");
            }
            return JSON.readTree(body);
        } catch (IOException malformed) {
            throw CredentialFailure.invalidRequest();
        }
    }

}
