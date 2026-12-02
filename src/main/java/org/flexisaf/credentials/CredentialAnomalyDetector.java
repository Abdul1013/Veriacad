package org.flexisaf.credentials;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Evaluates redacted verification events. Consumed by investigation worker and rule tests. */
final class CredentialAnomalyDetector {
    static final String RULE_VERSION = "revoked-checks-v1";
    static final int WINDOW_SECONDS = 600;
    static final int DISTINCT_EVENT_THRESHOLD = 5;
    static final int MAX_BATCH_SIZE = 5000;

    record VerificationEvent(String eventId, String credentialAlias, String result, Instant occurredAt) {
        VerificationEvent {
            Objects.requireNonNull(eventId);
            Objects.requireNonNull(credentialAlias);
            Objects.requireNonNull(result);
            Objects.requireNonNull(occurredAt);
        }
    }

    record ReviewCandidate(String credentialAlias, Instant windowStart, List<String> evidenceIds, String ruleVersion) {}

    List<ReviewCandidate> evaluate(List<VerificationEvent> events) {
        if (events.size() > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Verification event batch exceeds the configured bound.");
        }
        Map<WindowKey, Set<String>> evidenceByWindow = new HashMap<>();
        for (VerificationEvent event : events) {
            if (!"REVOKED".equals(event.result())) {
                continue;
            }
            Instant windowStart = fixedWindowStart(event.occurredAt());
            WindowKey key = new WindowKey(event.credentialAlias(), windowStart);
            evidenceByWindow.computeIfAbsent(key, ignored -> new HashSet<>()).add(event.eventId());
        }
        List<ReviewCandidate> candidates = new ArrayList<>();
        evidenceByWindow.forEach((key, evidenceIds) -> {
            if (evidenceIds.size() >= DISTINCT_EVENT_THRESHOLD) {
                List<String> orderedEvidence = evidenceIds.stream().sorted().toList();
                candidates.add(new ReviewCandidate(key.credentialAlias(), key.windowStart(), orderedEvidence,
                        RULE_VERSION));
            }
        });
        return candidates.stream()
                .sorted(Comparator.comparing(ReviewCandidate::windowStart).thenComparing(ReviewCandidate::credentialAlias))
                .toList();
    }

    private static Instant fixedWindowStart(Instant occurredAt) {
        long startEpochSeconds = Math.floorDiv(occurredAt.getEpochSecond(), WINDOW_SECONDS) * WINDOW_SECONDS;
        return Instant.ofEpochSecond(startEpochSeconds);
    }

    private record WindowKey(String credentialAlias, Instant windowStart) {}
}
