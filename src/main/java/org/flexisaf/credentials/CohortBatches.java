package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Runs one bounded batch transaction and stores a tenant-scoped, redacted outcome per row. */
@Service
@Profile("private")
class CohortBatches {
    record Result(boolean created,JsonNode report) {}
    private final JdbcTemplate jdbc;
    private final CampusWallet wallet;
    CohortBatches(JdbcTemplate jdbc, CampusWallet wallet) {this.jdbc=jdbc; this.wallet=wallet;}

    @Transactional(timeout=60)
    public Result submit(CampusIdentity registrar,UUID requestKey,CohortUpload upload) {
        UUID batch=UUID.randomUUID();
        String school=registrar.institution();
        int created=jdbc.update("""
            INSERT INTO campus_upload_batches(id,institution,registrar,request_key,request_digest,total) VALUES(?,?,?,?,?,?)
            ON CONFLICT(institution,request_key) DO NOTHING
            """,batch,school,registrar.id(),requestKey,upload.digest(),upload.rows().size());
        if (created==0) {
            return jdbc.queryForObject("SELECT request_digest,result FROM campus_upload_batches WHERE institution=? AND request_key=?",
                (r,n)->{
                    if (!upload.digest().equals(r.getString(1))) throw new CredentialFailure(HttpStatus.CONFLICT,"idempotency_conflict");
                    return new Result(false,parse(r.getString(2)));
                },school,requestKey);
        }
        var report=CohortUpload.JSON.createObjectNode();
        report.put("id",batch.toString()); report.put("total",upload.rows().size());
        var outcomes=report.putArray("rows");
        Set<CampusAward> seen=new HashSet<>();
        int success=0, position=0;
        for (JsonNode row:upload.rows()) {
            position++;
            var outcome=outcomes.addObject().put("row",position);
            CampusAward award;
            try {
                award=CampusAward.parse(CampusInput.fields(row,CohortUpload.COLUMNS));
            } catch (CredentialFailure invalid) {
                outcome.put("error","invalid_award");
                continue;
            }
            if (!seen.add(award)) {
                outcome.put("error","duplicate_row"); continue;
            }
            UUID rowKey=UUID.nameUUIDFromBytes((batch+":"+position).getBytes(StandardCharsets.UTF_8));
            outcome.put("awardId",wallet.issue(registrar,award,rowKey).id().toString());
            success++;
        }
        int failed=position-success;
        String state=success==0?"FAILED":failed==0?"COMPLETED":"PARTIAL_FAILURE";
        report.put("succeeded",success).put("failed",failed).put("state",state);
        jdbc.update("UPDATE campus_upload_batches SET succeeded=?,failed=?,state=?,result=CAST(? AS jsonb) WHERE id=?",
            success,failed,state,report.toString(),batch);
        return new Result(true,report);
    }

    JsonNode report(CampusIdentity registrar,UUID id) {
        var rows=jdbc.query("SELECT result FROM campus_upload_batches WHERE id=? AND institution=?",
            (r,n)->parse(r.getString(1)),id,registrar.institution());
        if (rows.isEmpty()) throw new CredentialFailure(HttpStatus.NOT_FOUND,"batch_unavailable");
        return rows.getFirst();
    }
    private JsonNode parse(String stored) {
        try {return CohortUpload.JSON.readTree(stored);}
        catch (java.io.IOException failure) {throw new IllegalStateException("Invalid stored batch report",failure);}
    }
}
