package org.gu.fms.server.platform.jobs;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * The JobRunr dashboard can delete and re-run jobs and listens on its own port, outside Spring Security. Outside the
 * dev profile the server refuses to start if it is switched on without a user and a password
 * ({@code FMS_JOBS_DASHBOARD_USER} / {@code FMS_JOBS_DASHBOARD_PASSWORD}). Its port must stay closed to the internet
 * even with a password (basic authentication only): reach it through a VPN or an SSH tunnel.
 */
@Component
class JobsDashboardGuard implements InitializingBean {

    private final Environment environment;

    JobsDashboardGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        boolean enabled = environment.getProperty("jobrunr.dashboard.enabled", Boolean.class, false);
        if (enabled && !environment.matchesProfiles("dev")
                && (isBlank(environment.getProperty("jobrunr.dashboard.username"))
                || isBlank(environment.getProperty("jobrunr.dashboard.password")))) {
            throw new IllegalStateException("The JobRunr dashboard is enabled without a user and a password: set "
                    + "FMS_JOBS_DASHBOARD_USER and FMS_JOBS_DASHBOARD_PASSWORD, or FMS_JOBS_DASHBOARD=false");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
