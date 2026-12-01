package org.gu.fms.server.dev;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** DEV ONLY: id of the demo organisation, set at startup by {@link DevDataInitializer}. */
@Component
@Profile("dev")
public class DevOrganisation {

    private volatile Long id;

    public Long id() {
        return id;
    }

    void set(Long id) {
        this.id = id;
    }
}
