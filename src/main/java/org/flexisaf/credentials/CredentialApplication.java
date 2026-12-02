package org.flexisaf.credentials;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Starts the web service. Depends on Spring Boot and serves the JVM entry point. */
@SpringBootApplication
public class CredentialApplication {
    public static void main(String[] args) {
        SpringApplication.run(CredentialApplication.class, args);
    }
}
