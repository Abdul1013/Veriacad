package org.flexisaf.credentials;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Scores the production rule on eight explicitly labeled synthetic episodes; writes results under target. */
class DetectorEvaluationTest {
    @Test void reportFalseAlarmsAndBoundaryMisses() throws Exception {
        var json=new ObjectMapper();
        var detector=new CredentialAnomalyDetector();
        int tp=0,tn=0,fp=0,fn=0;
        var details=new ArrayList<Map<String,Object>>();
        for(var episode:json.readTree(Files.readString(Path.of("data/detector-evaluation.json")))){
            var events=new ArrayList<CredentialAnomalyDetector.VerificationEvent>();
            for(var seconds:episode.get("events")){
                events.add(new CredentialAnomalyDetector.VerificationEvent("event-"+seconds.asInt(),"alias","REVOKED",Instant.ofEpochSecond(seconds.asInt())));
            }
            boolean flagged=!detector.evaluate(events).isEmpty(),expected=episode.get("review").asBoolean();
            if(flagged && expected)tp++;else if(flagged)fp++;else if(expected)fn++;else tn++;
            details.add(Map.of("episode",episode.get("episode").asText(),"expected",expected,"flagged",flagged));
        }
        var report=Map.of("episodes",details,"true_positive",tp,"false_positive",fp,"true_negative",tn,"false_negative",fn,
            "precision",1.0*tp/(tp+fp),"recall",1.0*tp/(tp+fn));
        Files.writeString(Path.of("target/detector-evaluation.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(report)+"\n");
        assertArrayEquals(new int[]{2,1,4,1},new int[]{tp,fp,tn,fn});
    }
}
