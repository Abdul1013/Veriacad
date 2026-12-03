package org.flexisaf.credentials;

import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import static org.junit.jupiter.api.Assertions.*;

/** PostgreSQL HTTP contract plus upgrade, hash proof and rollback drills on a disposable v2 database. */
@EnabledIfEnvironmentVariable(named="DATABASE_URL", matches="jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/credential_acceptance")
@ActiveProfiles({"private","public","worker"})
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CredentialApiIntegrationTest extends LifecycleContract {
    private static final String AUDITOR = "private-test-only-auditor-000000000000";
    private static final String VERIFY = "/api/auditor/chain/verify";
    private static final String EXPORT = "/api/auditor/events/export";
    @Autowired DataSource dataSource;

    @BeforeAll
    void migratePopulatedDatabase() throws Exception {
        var award = request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE,UUID.randomUUID());
        String id = payload(award.getBody()).get("id").asText();
        assertEquals(200, post("/api/credentials/"+id+"/revocations",REGISTRAR,REASON).getStatusCode().value());
        assertEquals(200, get("/api/credentials/"+id+"/verification",null).getStatusCode().value());
        jdbc.execute("CREATE ROLE award_private");
        var flyway = Flyway.configure().dataSource(dataSource).baselineOnMigrate(true).baselineVersion("2").load();
        assertEquals(1, flyway.migrate().migrationsExecuted);
        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertEquals(1,count("SELECT count(*) FROM audit_events WHERE sequence_no=1 AND detail LIKE 'prior_lifecycle_events=2,%'"));
        assertTrue(get("/api/reviews/"+id,REVIEW_A).getBody().contains("Duplicate entry"));
        assertEquals(1,count("SELECT count(*) FROM verification_events WHERE processed=false"));
    }

    @Test
    void auditorProofMatchesExportAndIdentifiesChangedHistory() throws Exception {
        assertEquals(401, get(VERIFY,REGISTRAR).getStatusCode().value());
        assertEquals(401, get(EXPORT,null).getStatusCode().value());
        assertEquals(400, get(EXPORT+"?format=html",AUDITOR).getStatusCode().value());
        assertEquals(401, post("/api/operator/stop",AUDITOR,null).getStatusCode().value());
        var issued = request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE,UUID.randomUUID());
        String id = payload(issued.getBody()).get("id").asText();
        assertEquals(200, post("/api/credentials/"+id+"/revocations",REGISTRAR,REASON).getStatusCode().value());
        var exported = get(EXPORT,AUDITOR);
        var document = JSON.readTree(exported.getBody());
        var proof = document.path("proof");
        assertTrue(proof.path("verified").asBoolean());
        assertEquals(proof, JSON.readTree(get(VERIFY,AUDITOR).getBody()));
        assertEquals(proof.path("sequence").asInt(), document.path("events").size());
        assertFalse(exported.getBody().contains("Duplicate entry"));
        assertEquals(proof.path("hash").asText(), get(EXPORT+"?format=csv",AUDITOR).getHeaders().getFirst("X-Audit-Hash"));
        long sequence = jdbc.queryForObject("SELECT sequence_no FROM audit_events WHERE entity=? AND event_type='ISSUED'", Long.class,id);
        jdbc.update("UPDATE audit_events SET actor='changed' WHERE sequence_no=?",sequence);
        try {
            var broken = JSON.readTree(get(VERIFY,AUDITOR).getBody());
            assertFalse(broken.path("verified").asBoolean());
            assertEquals(sequence,broken.path("firstFailure").asLong());
        } finally { jdbc.update("UPDATE audit_events SET actor='issuer-demo' WHERE sequence_no=?",sequence); }
    }

    @Test
    void chainFailureRollsBackIssuance() {
        UUID requestKey = UUID.randomUUID();
        jdbc.execute("ALTER TABLE audit_events ADD CONSTRAINT test_chain_failure CHECK(event_type <> 'ISSUED') NOT VALID");
        try {
            assertEquals(503,request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE,requestKey).getStatusCode().value());
            assertEquals(0,count("SELECT count(*) FROM credentials WHERE request_key=?",requestKey));
        } finally { jdbc.execute("ALTER TABLE audit_events DROP CONSTRAINT test_chain_failure"); }
    }
}
