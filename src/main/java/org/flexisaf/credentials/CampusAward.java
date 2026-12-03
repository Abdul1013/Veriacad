package org.flexisaf.credentials;

import com.fasterxml.jackson.databind.JsonNode;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Defines the signed award fields shared by issuance, wallet reads and later disclosure. */
record CampusAward(String degreeLevel,String fieldOfStudy,String awardDate,String studentName,String enrollmentReference,String grade) {
    static CampusAward parse(JsonNode body) {
        String level=CampusInput.text(body,"degreeLevel",1,24);
        if (!Set.of("BACHELORS","MASTERS","PHD","DIPLOMA","POSTGRAD_CERTIFICATE").contains(level))
            throw CredentialFailure.invalidRequest();
        String date=CampusInput.text(body,"awardDate",10,10);
        try { LocalDate.parse(date); } catch(java.time.DateTimeException failure) { throw CredentialFailure.invalidRequest(); }
        String enrollment=CampusInput.text(body,"enrollmentReference",3,48);
        if (!enrollment.matches("[A-Za-z0-9-]+")) throw CredentialFailure.invalidRequest();
        return new CampusAward(level,CampusInput.text(body,"fieldOfStudy",1,120),date,
            CampusInput.text(body,"studentName",1,120),enrollment,CampusInput.text(body,"grade",0,12));
    }
    Map<String,String> claims(UUID id,String institution,String keyId) {
        return Map.of("format","vericred-campus-1","id",id.toString(),"institution",institution,"kid",keyId,
            "degreeLevel",degreeLevel,"fieldOfStudy",fieldOfStudy,"awardDate",awardDate,
            "studentName",studentName,"enrollmentReference",enrollmentReference,"grade",grade);
    }
    static Map<String,String> verified(ResultSet row,CampusSignatures keys) throws SQLException {
        var award=new CampusAward(row.getString("degree_level"),row.getString("field_of_study"),
            row.getDate("award_date").toLocalDate().toString(),row.getString("student_name"),
            row.getString("enrollment_ref"),row.getString("grade"));
        String key=row.getString("key_id"), institution=row.getString("institution");
        var claims=award.claims(row.getObject("id",UUID.class),institution,key);
        if (!key.startsWith(institution+".") || !keys.verify(key,claims,row.getString("signature")))
            throw new CredentialFailure(org.springframework.http.HttpStatus.CONFLICT,"TAMPER_DETECTED");
        return claims;
    }
}
