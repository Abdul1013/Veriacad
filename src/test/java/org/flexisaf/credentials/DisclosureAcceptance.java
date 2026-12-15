package org.flexisaf.credentials;

import static org.junit.jupiter.api.Assertions.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.fasterxml.jackson.databind.JsonNode;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.springframework.http.*;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

/** Reads a printed QR with an independent decoder and exercises the real scoped verifier and reviewer APIs. */
class DisclosureAcceptance {
    private final CredentialApiIntegrationTest api;
    private final String sharePath="/api/v1/public/verify/share";
    private final String serialPath="/api/v1/public/verify/serial";
    DisclosureAcceptance(CredentialApiIntegrationTest api){this.api=api;}
    void exercise() throws Exception {
        String password="academic-disclosure-test-password";
        String email="scoped@registrar.example",student="scoped-holder@example.test";
        var encoder=new Argon2PasswordEncoder(16,32,1,19456,2);
        api.jdbc.update("INSERT INTO campus_accounts(id,email,password_hash,role,institution) VALUES(?,?,?,'REGISTRAR','NORTH')",
            UUID.randomUUID(),email,encoder.encode(password));
        api.post("/api/v1/auth/students",null,json(Map.of("email",student,"password",password)));
        String holder=login(student,password),registrar=login(email,password);
        var award=Map.of("degreeLevel","PHD","fieldOfStudy","Informatics","awardDate","2026-12-01",
            "studentName","Synthetic Graduate","enrollmentReference","GRAD-TEST-027","grade","4.0");
        UUID id=UUID.fromString(tree(api.request(HttpMethod.POST,"/api/v1/registrar/awards",registrar,json(award),UUID.randomUUID())).get("id").asText());
        String privateRoute="/api/v1/registrar/awards/"+id,owned="/api/v1/wallet/awards/"+id;
        String claim=api.post(privateRoute+"/claim-code",registrar,"{}").getBody();
        assertEquals(204,api.post("/api/v1/wallet/claims",holder,claim).getStatusCode().value());
        String policy=json(Map.of("purpose","EMPLOYMENT","showGrade",false,"showReference",false,"expiresInDays",14,"maxViews",1));
        var share=tree(api.post(owned+"/shares",holder,policy));
        String tokenBody=token(share.get("verificationUrl").asText());
        var race=api.concurrently(()->api.post(sharePath,null,tokenBody));
        assertEquals(1,race.stream().filter(r->r.getStatusCode().value()==200).count());
        assertEquals(3,race.stream().filter(r->r.getStatusCode().value()==404).count());
        var employment=tree(race.stream().filter(r->r.getStatusCode().value()==200).findFirst().orElseThrow());
        assertFalse(employment.has("grade"));assertFalse(employment.has("enrollmentReference"));
        assertEquals("ACTIVE",employment.get("status").asText());
        var headers=new HttpHeaders();headers.setBearerAuth(holder);headers.setContentType(MediaType.APPLICATION_JSON);
        var pdf=api.http.exchange(owned+"/certificate",HttpMethod.POST,new HttpEntity<>(policy.replace("EMPLOYMENT","GRAD_ADMISSIONS")
            .replace("false","true").replace("\"maxViews\":1","\"maxViews\":100"),headers),byte[].class);
        assertEquals(200,pdf.getStatusCode().value());
        String scanned;
        try(var document=Loader.loadPDF(pdf.getBody())) {
            assertEquals(1,document.getNumberOfPages());
            var img=new PDFRenderer(document).renderImageWithDPI(0,288);
            int x=img.getWidth()*50/595-24, y=img.getHeight()*454/842-24, side=768;
            var qr=img.getSubimage(x,y,side,side);
            javax.imageio.ImageIO.write(qr,"png",Path.of("target/certificate-qr.png").toFile());
            int[] pixels=qr.getRGB(0,0,qr.getWidth(),qr.getHeight(),null,0,qr.getWidth());
            var source=new RGBLuminanceSource(qr.getWidth(),qr.getHeight(),pixels);
            var hints=Map.<DecodeHintType,Object>of(DecodeHintType.TRY_HARDER,true,
                DecodeHintType.POSSIBLE_FORMATS,List.of(BarcodeFormat.QR_CODE));
            scanned=new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)),hints).getText();
        }
        String scannedToken=token(scanned);
        assertEquals("4.0",tree(api.post(sharePath,null,scannedToken)).get("grade").asText());
        String serial=json(Map.of("serial",CertificateSerial.forAward(id)));
        String decision=json(Map.of("reasonCode","ISSUANCE_ERROR","publicReason","The school replaced this certificate.",
            "internalNotes","Private synthetic review notes.","reviewer","reviewer-b","confirmPublicStatement",true));
        assertEquals(200,api.post(privateRoute+"/revoke",registrar,decision).getStatusCode().value());
        assertEquals(409,api.post(privateRoute+"/revoke",registrar,decision.replace("replaced","corrected")).getStatusCode().value());
        assertEquals("{\"status\":\"REVOKED\"}",api.post(serialPath,null,serial).getBody());
        var result=tree(api.post(sharePath,null,scannedToken));assertTrue(result.has("revokedAt"));
        assertEquals("ISSUANCE_ERROR",result.get("reasonCode").asText());assertFalse(result.toString().contains("Private synthetic"));
        assertEquals(404,api.get("/api/reviews/campus/"+id,LifecycleContract.REVIEW_A).getStatusCode().value());
        assertTrue(api.get("/api/reviews/campus/"+id,LifecycleContract.REVIEW_B).getBody().contains("Private synthetic review notes"));
        api.jdbc.update("UPDATE campus_awards SET grade='0.0' WHERE id=?",id);
        assertEquals(409,api.post(sharePath,null,scannedToken).getStatusCode().value());
        api.jdbc.update("UPDATE campus_awards SET grade='4.0' WHERE id=?",id);
        String shareId=pdf.getHeaders().getFirst("X-Share-Id");
        assertEquals(204,api.post("/api/v1/wallet/shares/"+shareId+"/withdraw",holder,"{}").getStatusCode().value());
        assertEquals(404,api.post(sharePath,null,scannedToken).getStatusCode().value());
        var timings=new ArrayList<Long>();
        for(int i=0;i<100;i++){
            long start=System.nanoTime();
            assertEquals(200,api.post(serialPath,null,serial).getStatusCode().value());
            timings.add(System.nanoTime()-start);
        }
        Collections.sort(timings);
        var evidence=Map.of("qrDecodedFromRenderedPdf",true,"simultaneousFinalViewSuccesses",1,
            "otherFinalViewResponses",404,"scopedReasonVisible",true,"manualReasonVisible",false,
            "privateNotesVisibleOnlyToAssignee",true,"storedClaimChange",409,"withdrawnLink",404,
            "warmLoopbackP95Milliseconds",timings.get(94)/1000000d,"completedSequentialRequests",100);
        Files.writeString(Path.of("target/disclosure-acceptance.json"),LifecycleContract.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(evidence));
    }
    private String login(String email,String secret) throws Exception {
        return tree(api.post("/api/v1/auth/login",null,json(Map.of("email",email,"password",secret)))).get("accessToken").asText();
    }
    private String token(String url) throws Exception {return json(Map.of("token",URI.create(url).getFragment()));}
    private String json(Object value) throws Exception {return LifecycleContract.JSON.writeValueAsString(value);}
    private JsonNode tree(ResponseEntity<String> reply) throws Exception {return LifecycleContract.JSON.readTree(reply.getBody());}
}
