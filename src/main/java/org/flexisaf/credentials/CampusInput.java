package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashSet;
import java.util.Set;

/** Validates bounded JSON objects and literal strings across private campus endpoints. */
final class CampusInput {
    static JsonNode fields(HttpServletRequest request, String... names) {
        return fields(CredentialRequest.readObject(request),names);
    }
    static JsonNode fields(JsonNode body,String... names) {
        var actual = new HashSet<String>();
        if (body == null || !body.isObject()) throw CredentialFailure.invalidRequest();
        body.fieldNames().forEachRemaining(actual::add);
        if (!actual.equals(Set.of(names))) throw CredentialFailure.invalidRequest();
        return body;
    }
    static String text(JsonNode body, String field, int min, int max) {
        JsonNode value = body.get(field);
        if (value == null || !value.isTextual()) throw CredentialFailure.invalidRequest();
        String text = value.textValue();
        if (text.length()<min || text.length()>max || !text.equals(text.strip()) ||
                text.codePoints().anyMatch(Character::isISOControl)) throw CredentialFailure.invalidRequest();
        return text;
    }
    private CampusInput() {}
}
