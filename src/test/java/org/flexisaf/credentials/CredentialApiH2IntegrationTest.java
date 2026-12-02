package org.flexisaf.credentials;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
/** Fast HTTP contract against an isolated in-memory database. */
@ActiveProfiles({"private","public","worker"})
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "spring.datasource.url=jdbc:h2:mem:contract;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE","spring.datasource.username=sa","spring.datasource.password="})
class CredentialApiH2IntegrationTest extends LifecycleContract {}
