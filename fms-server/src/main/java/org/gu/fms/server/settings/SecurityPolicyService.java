package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.security.SessionPolicy;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.settings.api.SecurityPolicyForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Settings › Security (owner): sign-out after inactivity for every member of the organisation ({@link SessionPolicy}).
 * Read without a tenant context by the session code ({@link #policyOf}): a refresh is not an authenticated API call.
 */
@Service
@Transactional(readOnly = true)
public class SecurityPolicyService extends SettingsFormService<SessionPolicy, SecurityPolicyForm> {

    static final String IDLE = "security.idleTimeoutMinutes";

    public SecurityPolicyService(SettingsStore store, OrganizationService organisations, SettingsAccess access) {
        super(store, organisations, access);
    }

    /** Policy of an organisation, for the session checks (no access check, no tenant context needed). */
    public SessionPolicy policyOf(long organisationId) {
        return parse(store.read(organisationId, keys()).get(IDLE));
    }

    @Override
    protected String name() {
        return "security";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.SECURITY;
    }

    @Override
    protected List<String> keys() {
        return List.of(IDLE);
    }

    @Override
    protected SessionPolicy read(SettingsStore.Snapshot stored, OrganizationEntity org) {
        return parse(stored.get(IDLE));
    }

    @Override
    protected Map<String, String> write(SessionPolicy p) {
        return Map.of(IDLE, Integer.toString(p.idleTimeoutMinutes()));
    }

    @Override
    protected SessionPolicy fromForm(SecurityPolicyForm f, OrganizationEntity org) {
        if (f.idleTimeoutMinutes() == null) {
            throw ValidationException.of(FieldError.of("idleTimeoutMinutes", "validation.required"));
        }
        return new SessionPolicy(f.idleTimeoutMinutes());
    }

    @Override
    protected SecurityPolicyForm toForm(SessionPolicy p, long version, OrganizationEntity org) {
        return new SecurityPolicyForm(version, p.idleTimeoutMinutes(), SessionPolicy.MIN_IDLE_MINUTES,
                SessionPolicy.MAX_IDLE_MINUTES);
    }

    @Override
    protected List<FieldError> validate(SessionPolicy p, SessionPolicy before, OrganizationEntity org) {
        return p.validate();
    }

    static SessionPolicy parse(String text) {
        if (text == null) {
            return SessionPolicy.DEFAULT;
        }
        try {
            return SessionPolicy.clamped(Integer.parseInt(text.strip()));
        } catch (NumberFormatException e) {
            return SessionPolicy.DEFAULT;
        }
    }
}
