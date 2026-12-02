package org.flexisaf.credentials;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
/** Real PostgreSQL HTTP contract. ops/test-postgres.sh supplies an isolated, empty database. */
@EnabledIfEnvironmentVariable(named="DATABASE_URL",matches="jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/credential_acceptance")
@ActiveProfiles({"private","public","worker"})
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class CredentialApiIntegrationTest extends LifecycleContract {}
