package org.flexisaf.credentials;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import jakarta.servlet.http.HttpServletRequest;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import org.apache.commons.csv.*;
import org.springframework.http.HttpStatus;

/** Parses bounded UTF-8 CSV/JSON in memory. Row validation belongs to CampusAward. */
record CohortUpload(List<JsonNode> rows,String digest) {
    static final String[] COLUMNS={"degreeLevel","fieldOfStudy","awardDate","studentName","enrollmentReference","grade"};
    static final ObjectMapper JSON=new ObjectMapper().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
        .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    static CohortUpload read(HttpServletRequest request) {
        String type=Objects.toString(request.getContentType(),"").split(";",2)[0].strip().toLowerCase(Locale.ROOT);
        if (!Set.of("application/json","text/csv").contains(type))
            throw new CredentialFailure(HttpStatus.UNSUPPORTED_MEDIA_TYPE,"csv_or_json_required");
        try {
            byte[] bytes=request.getInputStream().readNBytes(1048577);
            if (bytes.length>1048576) throw tooLarge();
            String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            List<JsonNode> rows=new ArrayList<>();
            if (type.equals("application/json")) {
                JsonNode array=JSON.readTree(text);
                if (array==null || !array.isArray()) throw CredentialFailure.invalidRequest();
                if (array.size()>1000) throw tooLarge();
                array.forEach(rows::add);
            } else {
                var format=CSVFormat.RFC4180.builder().setHeader().setSkipHeaderRecord(true)
                    .setDuplicateHeaderMode(DuplicateHeaderMode.DISALLOW).get();
                try (var parser=format.parse(new StringReader(text))) {
                    if (!Set.copyOf(parser.getHeaderNames()).equals(Set.of(COLUMNS))) throw CredentialFailure.invalidRequest();
                    for (var record:parser) {
                        if (rows.size()==1000) throw tooLarge();
                        var row=JSON.createObjectNode();
                        if (record.isConsistent()) for (var column:COLUMNS) row.put(column,record.get(column));
                        rows.add(row);
                    }
                }
            }
            if (rows.isEmpty()) throw CredentialFailure.invalidRequest();
            return new CohortUpload(rows,CampusTokens.digest(type+"\n"+text));
        } catch (IOException | IllegalArgumentException | UncheckedIOException failure) { throw CredentialFailure.invalidRequest(); }
    }
    private static CredentialFailure tooLarge() {return new CredentialFailure(HttpStatus.PAYLOAD_TOO_LARGE,"batch_limit");}
}
