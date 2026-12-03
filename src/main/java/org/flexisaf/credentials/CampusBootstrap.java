package org.flexisaf.credentials;

import java.util.Locale;
import java.util.UUID;
import org.springframework.boot.*;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/** One-shot synthetic registrar provisioning after Flyway. Re-running preserves existing passwords. */
@Component
@Profile("migrate")
class CampusBootstrap implements ApplicationRunner {
    private final JdbcTemplate jdbc;
    private final Environment config;
    private final Argon2PasswordEncoder passwords;
    CampusBootstrap(JdbcTemplate jdbc, Environment config, Argon2PasswordEncoder passwords) {
        this.jdbc=jdbc; this.config=config; this.passwords=passwords;
    }
    public void run(ApplicationArguments args) {
        for (String institution : jdbc.queryForList("SELECT code FROM campus_institutions",String.class)) {
            String email = institution.toLowerCase(Locale.ROOT)+"@registrar.example";
            if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM campus_accounts WHERE email=?)",
                    Boolean.class,email))) continue;
            String secret = config.getRequiredProperty("CAMPUS_"+institution+"_PASSWORD");
            if (secret.length()<32) throw new IllegalStateException("Configure synthetic campus registrar passwords");
            jdbc.update("""
                INSERT INTO campus_accounts(id,email,password_hash,role,institution)
                VALUES(?,?,?,'REGISTRAR',?) ON CONFLICT(email) DO NOTHING
                """,UUID.randomUUID(),email,passwords.encode(secret),institution);
        }
    }
}
