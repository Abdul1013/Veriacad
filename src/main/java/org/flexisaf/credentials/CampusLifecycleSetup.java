package org.flexisaf.credentials;

import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Private startup task for verified, migration-enqueued historical awards. */
@Component
@Profile("private")
@ConditionalOnProperty(name="campus.state.backfill",havingValue="true")
class CampusLifecycleSetup implements ApplicationRunner {
    private final CampusState state;
    CampusLifecycleSetup(CampusState state) {this.state=state;}
    public void run(ApplicationArguments arguments){state.backfill();}
}
