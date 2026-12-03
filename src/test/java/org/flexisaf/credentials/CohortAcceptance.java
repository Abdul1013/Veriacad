package org.flexisaf.credentials;

import java.nio.file.*;
import java.util.*;
import org.springframework.http.*;
import static org.junit.jupiter.api.Assertions.*;

/** Runs real 500-row CSV and 1,000-row JSON requests in the disposable PostgreSQL contract. */
class CohortAcceptance {
    private final CredentialApiIntegrationTest api;
    CohortAcceptance(CredentialApiIntegrationTest api) {this.api=api;}
    void exercise() throws Exception {
        var encoder=new org.springframework.security.crypto.argon2.Argon2PasswordEncoder(16,32,1,19456,2);
        String password="synthetic-cohort-password", email="batch@registrar.example";
        api.jdbc.update("INSERT INTO campus_accounts(id,email,password_hash,role,institution) VALUES(?,?,?,'REGISTRAR','NORTH')",
            UUID.randomUUID(),email,encoder.encode(password));
        var login=api.post("/api/v1/auth/login",null,LifecycleContract.JSON.writeValueAsString(Map.of("email",email,"password",password)));
        String registrar=LifecycleContract.JSON.readTree(login.getBody()).get("accessToken").asText();
        StringBuilder csv=new StringBuilder(String.join(",",CohortUpload.COLUMNS)).append("\r\n");
        for (int row=0;row<500;row++)
            csv.append(row==0?"UNSUPPORTED":"MASTERS").append(",\"Computing, Systems\",2026-11-30,Synthetic Graduate,CSV-")
                .append(row==499?498:row).append(",4.0\r\n");
        var headers=new HttpHeaders();
        headers.setBearerAuth(registrar); headers.setContentType(MediaType.parseMediaType("text/csv"));
        headers.set("Idempotency-Key",UUID.randomUUID().toString());
        String route="/api/v1/registrar/batches";
        var upload=new HttpEntity<>(csv.toString(),headers);
        var response=api.http.exchange(route,HttpMethod.POST,upload,String.class);
        assertEquals(201,response.getStatusCode().value());
        var mixed=LifecycleContract.JSON.readTree(response.getBody());
        assertEquals(498,mixed.get("succeeded").asInt());
        assertEquals(2,mixed.get("failed").asInt());
        assertEquals("PARTIAL_FAILURE",mixed.get("state").asText());
        assertFalse(response.getBody().contains("Synthetic Graduate"));
        var replay=api.http.exchange(route,HttpMethod.POST,upload,String.class);
        assertEquals(200,replay.getStatusCode().value());
        assertEquals(mixed,LifecycleContract.JSON.readTree(replay.getBody()));
        assertEquals(mixed,LifecycleContract.JSON.readTree(api.get(route+"/"+mixed.get("id").asText(),registrar).getBody()));
        var array=LifecycleContract.JSON.createArrayNode();
        for (int i=0;i<1000;i++) array.addObject().put("degreeLevel","PHD").put("fieldOfStudy","Science")
            .put("awardDate","2026-11-30").put("studentName","Synthetic Graduate").put("enrollmentReference","JSON-"+i).put("grade","4.00");
        long start=System.nanoTime();
        var bulk=api.request(HttpMethod.POST,route,registrar,array.toString(),UUID.randomUUID());
        long elapsed=(System.nanoTime()-start)/1000000;
        assertEquals(201,bulk.getStatusCode().value());
        assertEquals(1000,LifecycleContract.JSON.readTree(bulk.getBody()).get("succeeded").asInt());
        var result=Map.of("csvRows",500,"csvSucceeded",498,"csvFailed",2,"jsonRows",1000,
            "elapsedMilliseconds",elapsed,"under15Seconds",elapsed<15000,"conditions",
            "One loopback HTTP request, single client, warm Spring Boot JVM, disposable PostgreSQL 16 in Docker, synthetic data");
        Files.writeString(Path.of("target/cohort-acceptance.json"),LifecycleContract.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(result));
    }
}
