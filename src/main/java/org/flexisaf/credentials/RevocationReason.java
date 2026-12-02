package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Set;

/** Validates the registrar's decision for private case storage. */
record RevocationReason(String code,String rationale,String reviewer) {
    static RevocationReason parse(JsonNode input) {
        if (input == null || !input.isObject() || (input.size()!=2 && input.size()!=3) || !input.path("code").isTextual()
            || !input.path("rationale").isTextual()) throw CredentialFailure.invalidRequest();
        String code = input.get("code").textValue();
        String rationale = input.get("rationale").textValue().strip();
        if (!Set.of("ISSUANCE_ERROR","DUPLICATE_AWARD","ELIGIBILITY_WITHDRAWN","AWARD_REPLACED").contains(code)
            || rationale.length()<8 || rationale.length()>320 || rationale.chars().anyMatch(Character::isISOControl))
            throw CredentialFailure.invalidRequest();
        String reviewer = input.path("reviewer").asText("reviewer-a");
        if ((input.size()==3 && !input.path("reviewer").isTextual()) || !Set.of("reviewer-a","reviewer-b").contains(reviewer))
            throw CredentialFailure.invalidRequest();
        return new RevocationReason(code,rationale,reviewer);
    }
}
