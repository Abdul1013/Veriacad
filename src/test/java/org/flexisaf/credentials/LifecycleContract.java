package org.flexisaf.credentials;

import static org.junit.jupiter.api.Assertions.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Shared HTTP, race and fencing contract for disposable H2 and PostgreSQL instances. */
abstract class LifecycleContract {
    static final String ISSUER="private-test-only-issuer-00000000000000";
    static final String REGISTRAR="private-test-only-registrar-000000000000";
    static final String OPERATOR="private-test-only-operator-000000000000";
    static final String REVIEW_A="private-test-only-reviewer-a-0000000000";
    static final String REVIEW_B="private-test-only-reviewer-b-0000000000";
    static final String ISSUE="{\"recipientReference\":\"GRAD-2026-001\",\"award\":\"Backend Engineering\"}";
    static final String REASON="{\"code\":\"ISSUANCE_ERROR\",\"rationale\":\"Duplicate entry in the synthetic register.\"}";
    static final ObjectMapper JSON=new ObjectMapper();
    @Autowired TestRestTemplate http;
    @Autowired JdbcTemplate jdbc;
    @Autowired InvestigationWorker worker;
    @Autowired PlatformTransactionManager manager;

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry p) throws Exception {
        KeyPair pair=KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        p.add("CAMPUS_SESSION_SECRET",()->"ab".repeat(32));
        p.add("CAMPUS_SIGNING_KEYS",()->"NORTH.v1="+Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
        p.add("CAMPUS_VERIFY_KEYS",()->"NORTH.v1="+Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        p.add("AUDITOR_TOKEN",()->"private-test-only-auditor-000000000000");
        p.add("ISSUER_TOKEN",()->ISSUER);p.add("REGISTRAR_TOKEN",()->REGISTRAR);
        p.add("OPERATOR_TOKEN",()->OPERATOR);p.add("REVIEWER_A_TOKEN",()->REVIEW_A);p.add("REVIEWER_B_TOKEN",()->REVIEW_B);
        p.add("CREDENTIAL_KEY_ID",()->"school-test");
        p.add("CREDENTIAL_TRUSTED_PUBLIC_KEYS",()->"school-test="+Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        p.add("CREDENTIAL_PRIVATE_KEY",()->Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()));
        p.add("spring.sql.init.mode",()->"always");
        p.add("worker.initial-delay-ms",()->"3600000");
        p.add("spring.main.web-application-type",()->"servlet");
    }
    ResponseEntity<String> request(HttpMethod method,String path,String token,String body,UUID key) {
        HttpHeaders headers=new HttpHeaders();
        if (token!=null) headers.setBearerAuth(token);
        if (key!=null) headers.set("Idempotency-Key",key.toString());
        if (body!=null) headers.setContentType(MediaType.APPLICATION_JSON);
        return http.exchange(path,method,new HttpEntity<>(body,headers),String.class);
    }
    ResponseEntity<String> get(String path,String token){return request(HttpMethod.GET,path,token,null,null);}
    ResponseEntity<String> post(String path,String token,String body){return request(HttpMethod.POST,path,token,body,null);}
    JsonNode payload(String token) throws Exception {
        return JSON.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
    }
    int count(String sql,Object...args){return jdbc.queryForObject(sql,Integer.class,args);}

    @Test
    void concurrentIssuanceAndRevocationCreateOneDecisionAndOneCase() throws Exception {
        UUID key=UUID.randomUUID();
        var results=concurrently(()->request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE,key));
        assertEquals(1,results.stream().filter(r->r.getStatusCode().value()==201).count());
        assertEquals(1,results.stream().map(ResponseEntity::getBody).distinct().count());
        String token=results.get(0).getBody();
        String id=payload(token).get("id").asText();
        assertEquals(409,request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE.replace("001","002"),key).getStatusCode().value());
        String route="/api/credentials/"+id;
        assertEquals("{\"status\":\"VALID\"}",get(route+"/verification",null).getBody());
        assertEquals(401,post(route+"/revocations",ISSUER,REASON).getStatusCode().value());
        assertEquals(400,post(route+"/revocations",REGISTRAR,"{}").getStatusCode().value());
        for (var reply:concurrently(()->post(route+"/revocations",REGISTRAR,REASON))) assertEquals(200,reply.getStatusCode().value());
        assertEquals(409,post(route+"/revocations",REGISTRAR,REASON.replace("Duplicate","Different")).getStatusCode().value());
        assertEquals(2,count("SELECT COUNT(*) FROM credential_audit_events WHERE credential_id=?",UUID.fromString(id)));
        assertEquals(404,get("/api/reviews/"+id,REVIEW_B).getStatusCode().value());
        assertTrue(get("/api/reviews/"+id,REVIEW_A).getBody().contains("Duplicate entry"));
        // Use real HTTP verification receipts. Fix their clock only in this test to avoid a wall-clock bucket rollover.
        for(int i=0;i<5;i++) assertEquals("{\"status\":\"REVOKED\"}",get(route+"/verification",null).getBody());
        jdbc.update("UPDATE verification_events SET occurred_at=TIMESTAMP '2026-12-01 09:01:00' WHERE alias=(SELECT alias FROM credentials WHERE id=?)",UUID.fromString(id));
        worker.tick();worker.tick();
        var view=JSON.readTree(get("/api/reviews/"+id,REVIEW_A).getBody());
        var cases=view.get("investigations");assertEquals(1,cases.size());
        var evidence=cases.get(0);assertEquals(5,evidence.get("evidence").size());
        String dispose="/api/reviews/cases/"+evidence.path("id").asText()+"/disposition";
        assertEquals(404,post(dispose,REVIEW_B,"{\"disposition\":\"BENIGN\"}").getStatusCode().value());
        assertEquals(200,post(dispose,REVIEW_A,"{\"disposition\":\"BENIGN\"}").getStatusCode().value());
        assertEquals(0,count("SELECT COUNT(*) FROM review_access WHERE reviewer='reviewer-b' AND credential_id=?",UUID.fromString(id)));
        jdbc.update("UPDATE verification_events SET processed=FALSE WHERE alias=(SELECT alias FROM credentials WHERE id=?)",UUID.fromString(id));
        worker.tick();worker.tick();
        var replayed=JSON.readTree(get("/api/reviews/"+id,REVIEW_A).getBody()).get("investigations");
        assertEquals(1,replayed.size());
        assertEquals(5,replayed.get(0).get("event_count").asInt());
        assertEquals("BENIGN",replayed.get(0).get("disposition").asText());
    }

    @Test
    void acknowledgedStopFencesInflightBatchAndResumeReplaysPendingReceipts() {
        get("/api/credentials/"+UUID.randomUUID()+"/verification",null);
        var tx=new TransactionTemplate(manager);
        var batch=tx.execute(status->worker.claim());assertNotNull(batch);
        var prepared=worker.plan(batch);
        assertEquals(401,post("/api/operator/stop",REVIEW_A,null).getStatusCode().value());
        assertEquals(200,post("/api/operator/stop",OPERATOR,null).getStatusCode().value());
        tx.executeWithoutResult(status->worker.complete(batch,prepared));
        assertEquals("CANCELLED",jdbc.queryForObject("SELECT stage FROM worker_runs WHERE id=?",String.class,batch.run()));
        worker.tick();
        assertTrue(count("SELECT COUNT(*) FROM verification_events WHERE processed=FALSE")>0);
        assertEquals(200,post("/api/operator/resume",OPERATOR,null).getStatusCode().value());
        worker.tick();worker.tick();
        assertEquals(0,count("SELECT COUNT(*) FROM verification_events WHERE processed=FALSE"));
    }

    @Test
    void auditFailureRollsBackDecisionAndState() throws Exception {
        var issued=request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE,UUID.randomUUID());
        UUID id=UUID.fromString(payload(issued.getBody()).get("id").asText());
        jdbc.execute("ALTER TABLE credential_audit_events ADD CONSTRAINT simulate_audit_failure CHECK (credential_id <> '"+id+"' OR event_type <> 'REVOKED')");
        try {
            assertEquals(503,post("/api/credentials/"+id+"/revocations",REGISTRAR,REASON).getStatusCode().value());
            assertEquals(0,count("SELECT COUNT(*) FROM review_items WHERE credential_id=?",id));
            assertEquals("{\"status\":\"VALID\"}",get("/api/credentials/"+id+"/verification",null).getBody());
        } finally {jdbc.execute("ALTER TABLE credential_audit_events DROP CONSTRAINT simulate_audit_failure");}
    }

    @Test
    void malformedRequestsPrivateAuditAndSignedStatusFailClosed() throws Exception {
        assertEquals(400,get("/api/credentials/bad/verification",null).getStatusCode().value());
        assertEquals(401,get("/api/audit",null).getStatusCode().value());
        assertEquals(401,get("/api/reviews",OPERATOR).getStatusCode().value());
        assertEquals(400,request(HttpMethod.POST,"/api/credentials",ISSUER,"{}",UUID.randomUUID()).getStatusCode().value());
        assertEquals(413,request(HttpMethod.POST,"/api/credentials",ISSUER,"x".repeat(1025),UUID.randomUUID()).getStatusCode().value());
        assertEquals(404,request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE.replace("001","099"),UUID.randomUUID()).getStatusCode().value());
        String award=request(HttpMethod.POST,"/api/credentials",ISSUER,ISSUE,UUID.randomUUID()).getBody();
        UUID id=UUID.fromString(payload(award).get("id").asText());
        String path="/api/credentials/"+id+"/verification";
        String assigned=REASON.substring(0,REASON.length()-1)+",\"reviewer\":\"reviewer-b\"}";
        assertEquals(200,post("/api/credentials/"+id+"/revocations",REGISTRAR,assigned).getStatusCode().value());
        assertEquals(200,get("/api/reviews/"+id,REVIEW_B).getStatusCode().value());
        assertEquals(404,get("/api/reviews/"+id,REVIEW_A).getStatusCode().value());
        jdbc.update("UPDATE credentials SET lifecycle_status='VALID' WHERE id=?",id);
        assertEquals("{\"status\":\"UNVERIFIABLE\"}",get(path,null).getBody());
    }

    List<ResponseEntity<String>> concurrently(Callable<ResponseEntity<String>> job) throws Exception {
        try(var pool=Executors.newVirtualThreadPerTaskExecutor()) {
            var gate=new CountDownLatch(1);
            var futures=new ArrayList<Future<ResponseEntity<String>>>();
            for(int i=0;i<4;i++)futures.add(pool.submit(()->{gate.await();return job.call();}));
            gate.countDown();var results=new ArrayList<ResponseEntity<String>>();
            for(var f:futures)results.add(f.get(15,TimeUnit.SECONDS));
            return results;
        }
    }
}
