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
        jdbc.execute("CREATE ROLE award_public");
        var flyway = Flyway.configure().dataSource(dataSource).baselineOnMigrate(true).baselineVersion("2").load();
        assertEquals(5, flyway.migrate().migrationsExecuted);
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
    void holderClaimRefreshAndStoredAwardIntegrity() throws Exception {
        String password="synthetic-wallet-contract-password";
        var encoder=new org.springframework.security.crypto.argon2.Argon2PasswordEncoder(16,32,1,19456,2);
        jdbc.update("INSERT INTO campus_accounts(id,email,password_hash,role,institution) VALUES(?,?,?,'REGISTRAR','NORTH')",
            UUID.randomUUID(),"north@registrar.example",encoder.encode(password));
        String student=JSON.writeValueAsString(java.util.Map.of("email","student@example.test","password",password));
        assertEquals(201,post("/api/v1/auth/students",null,student).getStatusCode().value());
        var session=JSON.readTree(post("/api/v1/auth/login",null,student).getBody());
        String holder=session.get("accessToken").asText();
        String staff=JSON.readTree(post("/api/v1/auth/login",null,student.replace("student@example.test","north@registrar.example"))
            .getBody()).get("accessToken").asText();
        assertTrue(JSON.readTree(get("/api/v1/wallet",holder).getBody()).get("awards").isEmpty());
        var input=JSON.writeValueAsString(java.util.Map.of("degreeLevel","PHD","fieldOfStudy","Computing",
            "awardDate","2026-12-01","studentName","Synthetic Student","enrollmentReference","NORTH-001","grade","4.0"));
        assertEquals(403,request(HttpMethod.POST,"/api/v1/registrar/awards",holder,input,UUID.randomUUID()).getStatusCode().value());
        var issued=request(HttpMethod.POST,"/api/v1/registrar/awards",staff,input,UUID.randomUUID());
        assertEquals(201,issued.getStatusCode().value());
        UUID id=UUID.fromString(JSON.readTree(issued.getBody()).get("id").asText());
        String claimBody=post("/api/v1/registrar/awards/"+id+"/claim-code",staff,"{}").getBody();
        var outcomes=concurrently(()->post("/api/v1/wallet/claims",holder,claimBody));
        assertEquals(1,outcomes.stream().filter(r->r.getStatusCode().value()==204).count());
        assertEquals(3,outcomes.stream().filter(r->r.getStatusCode().value()==404).count());
        assertEquals(1,JSON.readTree(get("/api/v1/wallet",holder).getBody()).get("awards").size());
        jdbc.update("UPDATE campus_awards SET grade='3.5' WHERE id=?",id);
        assertEquals(409,get("/api/v1/wallet",holder).getStatusCode().value());
        String refresh=JSON.writeValueAsString(java.util.Map.of("refreshToken",session.get("refreshToken").asText()));
        var rotated=JSON.readTree(post("/api/v1/auth/refresh",null,refresh).getBody());
        assertTrue(rotated.has("accessToken"));
        assertEquals(401,post("/api/v1/auth/refresh",null,refresh).getStatusCode().value());
        String later=JSON.writeValueAsString(java.util.Map.of("refreshToken",rotated.get("refreshToken").asText()));
        assertEquals(401,post("/api/v1/auth/refresh",null,later).getStatusCode().value());
        assertTrue(JSON.readTree(get(VERIFY,AUDITOR).getBody()).get("verified").asBoolean());
    }

    @Test
    void scopedCertificateAndRevocation() throws Exception {
        new DisclosureAcceptance(this).exercise();
    }
    @Test
    void mixedCohortAndThousandRowBudget() throws Exception {
        new CohortAcceptance(this).exercise();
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
