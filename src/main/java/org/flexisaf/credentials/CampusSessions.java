package org.flexisaf.credentials;

import java.time.OffsetDateTime;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owns student registration, Argon2id login and transactionally rotated refresh-token families. */
@Service
@Profile("private")
class CampusSessions {
    record Session(String accessToken, String refreshToken, int expiresIn) {}
    private record Account(CampusIdentity identity,String password) {}
    private record Family(CampusIdentity account,UUID id,String digest,boolean active) {}
    private final JdbcTemplate jdbc;
    private final Argon2PasswordEncoder passwords;
    private final CampusTokens tokens;
    private final String dummyHash;
    private final Semaphore hashingSlots = new Semaphore(3);
    CampusSessions(JdbcTemplate jdbc,Argon2PasswordEncoder passwords,CampusTokens tokens) {
        this.jdbc=jdbc; this.passwords=passwords; this.tokens=tokens;
        dummyHash=passwords.encode(CampusTokens.opaque());
    }
    String email(String input) {
        String email=input.toLowerCase(Locale.ROOT);
        if (!email.matches("[a-z0-9._%+\\-]+@[a-z0-9.\\-]+\\.[a-z]{2,}")) throw CredentialFailure.invalidRequest();
        return email;
    }
    private void acquire() {
        if (!hashingSlots.tryAcquire()) throw new CredentialFailure(HttpStatus.TOO_MANY_REQUESTS,"password_capacity");
    }
    void register(String email,String password) {
        String address=email(email);
        if (address.endsWith("@registrar.example")) throw CredentialFailure.invalidRequest();
        acquire();
        try {
            int created = jdbc.update("""
                INSERT INTO campus_accounts(id,email,password_hash) VALUES(?,?,?) ON CONFLICT(email) DO NOTHING
                """,UUID.randomUUID(),address,passwords.encode(password));
            if (created==0) throw new CredentialFailure(HttpStatus.CONFLICT,"account_unavailable");
        } finally { hashingSlots.release(); }
    }

    @Transactional
    public Session login(String email,String password) {
        var accounts=jdbc.query("SELECT id,role,institution,password_hash FROM campus_accounts WHERE email=?",
            (r,n)->new Account(new CampusIdentity(r.getObject(1,UUID.class),r.getString(2),r.getString(3)),r.getString(4)),email(email));
        acquire();
        try {
            boolean matches=passwords.matches(password,accounts.isEmpty()?dummyHash:accounts.getFirst().password());
            if (!matches || accounts.isEmpty()) throw CampusIdentity.unauthorized();
        } finally { hashingSlots.release(); }
        var identity=accounts.getFirst().identity();
        String raw=CampusTokens.opaque(), digest=CampusTokens.digest(raw);
        UUID family=UUID.randomUUID();
        jdbc.update("INSERT INTO campus_sessions(id,account_id,current_digest,expires_at) VALUES(?,?,?,?)",
            family,identity.id(),digest,OffsetDateTime.now().plusDays(7));
        remember(family,digest);
        return new Session(tokens.issue(identity),raw,900);
    }

    @Transactional
    public Optional<Session> refresh(String raw) {
        String digest=CampusTokens.digest(raw);
        var families=jdbc.query("""
            SELECT a.id,a.role,a.institution,s.id,s.current_digest,(NOT s.revoked AND s.expires_at>CURRENT_TIMESTAMP)
            FROM campus_refresh_tokens t JOIN campus_sessions s ON s.id=t.session_id JOIN campus_accounts a ON a.id=s.account_id
            WHERE t.digest=? FOR UPDATE OF s
            """,(r,n)->new Family(new CampusIdentity(r.getObject(1,UUID.class),r.getString(2),r.getString(3)),
                r.getObject(4,UUID.class),r.getString(5),r.getBoolean(6)),digest);
        if (families.isEmpty() || !families.getFirst().active()) return Optional.empty();
        Family family=families.getFirst();
        if (!family.digest().equals(digest)) {
            jdbc.update("UPDATE campus_sessions SET revoked=true WHERE id=?",family.id());
            return Optional.empty(); // Commit reuse detection before the controller reports 401.
        }
        String replacement=CampusTokens.opaque(), next=CampusTokens.digest(replacement);
        jdbc.update("UPDATE campus_sessions SET current_digest=? WHERE id=?",next,family.id());
        remember(family.id(),next);
        return Optional.of(new Session(tokens.issue(family.account()),replacement,900));
    }

    private void remember(UUID family,String digest) {
        jdbc.update("INSERT INTO campus_refresh_tokens(digest,session_id) VALUES(?,?)",digest,family);
    }
}
