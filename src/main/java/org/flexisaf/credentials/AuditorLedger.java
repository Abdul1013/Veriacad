package org.flexisaf.credentials;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Verifies and exports PostgreSQL ledger snapshots for AuditorController. */
@Service
@Profile("private")
class AuditorLedger {
    static final String GENESIS = "0".repeat(64);
    static final int MAX_EXPORT_ROWS = 50000;
    record Event(long sequence_no, String previous_hash, String institution, String actor,
                 String event_type, String entity, long recorded_us, String detail, String event_hash) {
        List<String> fields() {
            return List.of(Long.toString(sequence_no), previous_hash, institution, actor, event_type,
                entity, Long.toString(recorded_us), detail);
        }
    }
    record Proof(boolean verified, long sequence, String hash, Long firstFailure, String reason) {}
    private final JdbcTemplate jdbc;
    AuditorLedger(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    List<Event> snapshot() {
        var rows = jdbc.query("""
            SELECT sequence_no, previous_hash, institution, actor, event_type, entity, recorded_us, detail, event_hash
            FROM audit_events ORDER BY sequence_no LIMIT ?
            """, (r, index) -> new Event(r.getLong(1), r.getString(2), r.getString(3), r.getString(4),
                r.getString(5), r.getString(6), r.getLong(7), r.getString(8), r.getString(9)), MAX_EXPORT_ROWS + 1);
        if (rows.size() > MAX_EXPORT_ROWS)
            throw new CredentialFailure(HttpStatus.PAYLOAD_TOO_LARGE, "audit_snapshot_limit");
        return rows;
    }

    Proof verify(List<Event> events) {
        long position = 0;
        String previous = GENESIS;
        for (Event event : events) {
            if (event.sequence_no() != position + 1 || !event.previous_hash().equals(previous)
                    || !digest(event.fields()).equals(event.event_hash())
                    || (position == 0 && !event.event_type().equals("COVERAGE_START")))
                return new Proof(false, position, previous, position + 1, "chain_mismatch");
            position++;
            previous = event.event_hash();
        }
        if (position == 0) return new Proof(false, 0, GENESIS, 1L, "missing_coverage_start");
        return new Proof(true, position, previous, null, "internally_consistent");
    }

    private String digest(List<String> fields) {
        try {
            var hash = MessageDigest.getInstance("SHA-256");
            for (String value : fields) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                hash.update((bytes.length + ":").getBytes(StandardCharsets.US_ASCII));
                hash.update(bytes);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }
}
