package org.flexisaf.credentials;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.flexisaf.credentials.CredentialRepository.AuditEvent;
import org.flexisaf.credentials.CredentialRepository.StoredCredential;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Implements issuance and revocation transactions for CredentialController using CredentialRepository and CredentialSigner. */
@org.springframework.context.annotation.Profile("private")
@Service
class CredentialService {
    record IssueResult(UUID id, String signedAward, boolean created) {}

    private static final String ISSUER = "Capstone Demo School";

    private final CredentialRepository repository;
    private final CredentialSigner signer;
    private final ReviewLedger reviews;
    private final TransactionTemplate transaction;

    CredentialService(CredentialRepository repository, CredentialSigner signer, PlatformTransactionManager manager, ReviewLedger reviews) {
        this.repository = repository;
        this.reviews = reviews;
        this.signer = signer;
        this.transaction = new TransactionTemplate(manager);
        this.transaction.setTimeout(5);
    }

    IssueResult issue(UUID requestKey, CredentialRequest.Issuance issuance) {
        try {
            return transaction.execute(status -> {
                Optional<StoredCredential> existing = repository.findByRequestKey(requestKey);
                if (existing.isPresent()) {
                    return resolveReplay(existing.get(), issuance);
                }
                String recipientName = repository.findRecipientName(issuance.recipientReference())
                        .orElseThrow(() -> new CredentialFailure(HttpStatus.NOT_FOUND, "unknown_recipient"));
                UUID id = UUID.randomUUID();
                // PostgreSQL stores microseconds. Sign only the precision a database round trip preserves.
                Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
                String keyId = signer.activeKeyId();
                StoredCredential credential = new StoredCredential(id, ISSUER,
                        issuance.recipientReference(), recipientName, issuance.award(), issuedAt, keyId,
                        signer.signCredential(id.toString(), ISSUER, recipientName, issuance.award(), issuedAt),
                        "VALID", keyId, signer.signLifecycle(id.toString(), "VALID", issuedAt));
                repository.insert(credential, requestKey);
                repository.logEvent(id, "ISSUED", issuedAt);
                return new IssueResult(credential.id(), credential.issuanceSignature(), true);
            });
        } catch (DuplicateKeyException concurrentInsert) {
            // PostgreSQL aborts a transaction on a duplicate. Read the winning transaction after rollback.
            StoredCredential winner = repository.findByRequestKey(requestKey).orElseThrow(() -> concurrentInsert);
            return resolveReplay(winner, issuance);
        }
    }

    String revoke(UUID id, RevocationReason reason) {
        return transaction.execute(status -> {
            StoredCredential credential = repository.lockById(id).orElseThrow(
                    () -> new CredentialFailure(HttpStatus.NOT_FOUND, "unknown_credential"));
            requireAuthenticRecord(credential);
            if (credential.lifecycleStatus().equals("VALID")) {
                repository.revoke(id, signer.activeKeyId(),
                        signer.signLifecycle(id.toString(), "REVOKED", credential.issuedAt()));
                repository.logEvent(id, "REVOKED", Instant.now());
                reviews.assign(id, reason);
            } else {
                reviews.requireMatchingReason(id, reason);
            }
            return "REVOKED";
        });
    }

    List<AuditEvent> recentEvents() {
        return repository.recentEvents();
    }

    private IssueResult resolveReplay(StoredCredential existing, CredentialRequest.Issuance issuance) {
        requireAuthenticRecord(existing);
        if (!existing.recipientReference().equals(issuance.recipientReference())
                || !existing.award().equals(issuance.award())) {
            throw new CredentialFailure(HttpStatus.CONFLICT, "idempotency_conflict");
        }
        return new IssueResult(existing.id(), existing.issuanceSignature(), false);
    }

    private void requireAuthenticRecord(StoredCredential credential) {
        if (!signaturesMatch(credential)) {
            throw new CredentialFailure(HttpStatus.CONFLICT, "credential_integrity_failure");
        }
    }

    private boolean signaturesMatch(StoredCredential credential) {
        String state = credential.lifecycleStatus();
        return ISSUER.equals(credential.issuer()) && ("VALID".equals(state) || "REVOKED".equals(state))
                && signer.verifyCredential(credential.id().toString(), credential.issuer(),
                        credential.recipientName(), credential.award(), credential.issuedAt(), credential.keyId(),
                        credential.issuanceSignature())
                && signer.verifyLifecycle(credential.id().toString(), state, credential.issuedAt(),
                        credential.lifecycleKeyId(), credential.lifecycleSignature());
    }

}
