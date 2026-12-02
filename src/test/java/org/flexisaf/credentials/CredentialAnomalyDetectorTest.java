package org.flexisaf.credentials;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Covers threshold, duplicate delivery, result filtering and fixed-window boundaries. */
class CredentialAnomalyDetectorTest {
    private final CredentialAnomalyDetector detector = new CredentialAnomalyDetector();

    @Test
    void createsOneReviewCandidateForFiveDistinctRevokedChecks() {
        List<CredentialAnomalyDetector.VerificationEvent> events = List.of(
                event("e1", "REVOKED", "2026-12-01T08:01:00Z"),
                event("e2", "REVOKED", "2026-12-01T08:02:00Z"),
                event("e3", "REVOKED", "2026-12-01T08:03:00Z"),
                event("e4", "REVOKED", "2026-12-01T08:04:00Z"),
                event("e5", "REVOKED", "2026-12-01T08:05:00Z"),
                event("e5", "REVOKED", "2026-12-01T08:05:00Z"),
                event("e6", "VALID", "2026-12-01T08:06:00Z"));

        var candidates = detector.evaluate(events);

        assertEquals(1, candidates.size());
        assertEquals(List.of("e1", "e2", "e3", "e4", "e5"), candidates.getFirst().evidenceIds());
        assertEquals(Instant.parse("2026-12-01T08:00:00Z"), candidates.getFirst().windowStart());
        assertEquals(CredentialAnomalyDetector.RULE_VERSION, candidates.getFirst().ruleVersion());
    }

    @Test
    void doesNotCombineEventsAcrossWindowBoundaryOrCredentialAliases() {
        List<CredentialAnomalyDetector.VerificationEvent> events = List.of(
                event("e1", "REVOKED", "2026-12-01T08:58:00Z"),
                event("e2", "REVOKED", "2026-12-01T08:59:00Z"),
                event("e3", "REVOKED", "2026-12-01T08:59:30Z"),
                event("e4", "REVOKED", "2026-12-01T09:00:00Z"),
                event("e5", "REVOKED", "2026-12-01T09:01:00Z"),
                event("e6", "sha256:example-b", "REVOKED", "2026-12-01T08:58:00Z"),
                event("e7", "sha256:example-b", "REVOKED", "2026-12-01T08:59:00Z"));

        assertEquals(0, detector.evaluate(events).size());
    }

    private static CredentialAnomalyDetector.VerificationEvent event(String id, String result, String time) {
        return new CredentialAnomalyDetector.VerificationEvent(id, "sha256:example-a", result, Instant.parse(time));
    }

    private static CredentialAnomalyDetector.VerificationEvent event(
            String id, String alias, String result, String time) {
        return new CredentialAnomalyDetector.VerificationEvent(id, alias, result, Instant.parse(time));
    }
}
