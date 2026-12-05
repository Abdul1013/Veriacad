package org.flexisaf.credentials;

import java.util.Locale;
import java.util.UUID;

/** Printable serial and transcription checksum shared by certificate generation and manual verification. */
final class CertificateSerial {
    static String forAward(UUID id) {
        String base="VC-"+id.toString().toUpperCase(Locale.ROOT);
        return base+"-"+CampusTokens.digest(base).substring(0,4).toUpperCase(Locale.ROOT);
    }
    static UUID parse(String value) {
        String serial=value.toUpperCase(Locale.ROOT);
        try {
            UUID id=UUID.fromString(serial.substring(3,39));
            if (forAward(id).equals(serial)) return id;
        } catch (IllegalArgumentException | IndexOutOfBoundsException invalid) { /* Unavailable serial. */ }
        throw CampusState.unavailable();
    }
    private CertificateSerial() {}
}
