package org.flexisaf.credentials;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Persists credential state and audit events for CredentialService using the schema in schema.sql. */
@org.springframework.context.annotation.Profile("private")
@Repository
class CredentialRepository {
    record StoredCredential(UUID id, String issuer, String recipientReference, String recipientName, String award,
                            Instant issuedAt, String keyId, String issuanceSignature, String lifecycleStatus,
                            String lifecycleKeyId, String lifecycleSignature) {}
    record AuditEvent(UUID credentialId, String eventType, Instant occurredAt) {}

    private static final String SELECT_CREDENTIAL = """
            SELECT id, issuer, recipient_reference, recipient_name, award, issued_at, key_id,
                   issuance_signature, lifecycle_status, lifecycle_key_id, lifecycle_signature
            FROM credentials
            """;

    private final JdbcTemplate jdbc;

    CredentialRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    Optional<StoredCredential> findById(UUID id) {
        return jdbc.query(SELECT_CREDENTIAL + " WHERE id = ?", CredentialRepository::readCredential, id)
                .stream().findFirst();
    }

    Optional<StoredCredential> lockById(UUID id) {
        return jdbc.query(SELECT_CREDENTIAL + " WHERE id = ? FOR UPDATE", CredentialRepository::readCredential, id)
                .stream().findFirst();
    }

    Optional<StoredCredential> findByRequestKey(UUID requestKey) {
        return jdbc.query(SELECT_CREDENTIAL + " WHERE request_key = ?", CredentialRepository::readCredential, requestKey)
                .stream().findFirst();
    }

    Optional<String> findRecipientName(String reference) {
        return jdbc.query("SELECT recipient_name FROM demo_recipients WHERE recipient_reference = ?",
                (row, index) -> row.getString(1), reference).stream().findFirst();
    }

    void insert(StoredCredential credential, UUID requestKey) {
        jdbc.update("""
                INSERT INTO credentials
                    (id, issuer, recipient_reference, recipient_name, award, issued_at, key_id, issuance_signature,
                     lifecycle_status, lifecycle_key_id, lifecycle_signature, request_key, alias)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, credential.id(), credential.issuer(), credential.recipientReference(), credential.recipientName(),
                credential.award(), credential.issuedAt().atOffset(ZoneOffset.UTC), credential.keyId(),
                credential.issuanceSignature(), credential.lifecycleStatus(), credential.lifecycleKeyId(),
                credential.lifecycleSignature(), requestKey, UUID.randomUUID());
    }

    void revoke(UUID id, String keyId, String signature) {
        jdbc.update("""
                UPDATE credentials SET lifecycle_status = 'REVOKED', lifecycle_key_id = ?, lifecycle_signature = ?
                WHERE id = ?
                """, keyId, signature, id);
    }

    void logEvent(UUID credentialId, String eventType, Instant occurredAt) {
        jdbc.update("INSERT INTO credential_audit_events (credential_id, event_type, occurred_at) VALUES (?, ?, ?)",
                credentialId, eventType, occurredAt.atOffset(ZoneOffset.UTC));
    }

    List<AuditEvent> recentEvents() {
        return jdbc.query("""
                SELECT credential_id, event_type, occurred_at FROM credential_audit_events
                ORDER BY event_id DESC LIMIT 100
                """, (row, index) -> new AuditEvent(row.getObject("credential_id", UUID.class),
                row.getString("event_type"), row.getTimestamp("occurred_at").toInstant()));
    }

    private static StoredCredential readCredential(ResultSet row, int index) throws SQLException {
        return new StoredCredential(row.getObject("id", UUID.class), row.getString("issuer"),
                row.getString("recipient_reference"), row.getString("recipient_name"), row.getString("award"),
                row.getTimestamp("issued_at").toInstant(), row.getString("key_id"),
                row.getString("issuance_signature"), row.getString("lifecycle_status"),
                row.getString("lifecycle_key_id"), row.getString("lifecycle_signature"));
    }
}
