package org.gu.fms.server.settings;

import com.globalunderscore.subscription.core.model.Entitlements;
import com.globalunderscore.subscription.core.model.FeatureKey;
import com.globalunderscore.subscription.core.model.PlanCode;
import com.globalunderscore.subscription.core.service.EntitlementService;
import com.globalunderscore.subscription.spring.SubscriptionGuard;
import org.gu.fms.server.account.Role;
import org.gu.fms.server.platform.security.AuthenticatedUser;
import org.gu.fms.server.subscription.FmsFeatures;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The one place that decides who may change a setting or a module's data: the role ({@link SettingsSection},
 * {@link ModuleArea}), then the subscription
 * (writable, and the plan features of the gated fields). The web asks {@link #view()} to grey out what the server
 * would refuse anyway; hiding a field is comfort, the refusal happens here.
 */
@Component
public class SettingsAccess {

    /** Why a section cannot be changed. */
    public enum Reason { ROLE, SUBSCRIPTION }

    public record SectionAccess(boolean editable, Reason reason) {
    }

    /**
     * @param entitled    the current plan includes the feature and the subscription is writable
     * @param availableIn plans that include it, lowest first (for "available with Standard")
     */
    public record FeatureAccess(boolean entitled, List<String> availableIn) {
    }

    /**
     * @param modules what the member may change outside Settings (vehicles, drivers, maintenance, documents...)
     */
    public record AccessView(String role, boolean canWrite, Map<SettingsSection, SectionAccess> sections,
                             Map<ModuleArea, SectionAccess> modules, Map<String, FeatureAccess> features) {
    }

    private final SubscriptionGuard guard;
    private final EntitlementService entitlements;

    public SettingsAccess(SubscriptionGuard guard, EntitlementService entitlements) {
        this.guard = guard;
        this.entitlements = entitlements;
    }

    /** Before any change: 403 {@code access_denied} for the role, 402 {@code subscription_inactive} if read-only. */
    public void requireEdit(EditArea area) {
        if (!area.editableBy(currentRole())) {
            throw new AccessDeniedException("Role not allowed to change " + area);
        }
        guard.requireWritable();
    }

    /** The member's role allows changing this area (the subscription is not looked at). */
    public boolean roleCanEdit(EditArea area) {
        return area.editableBy(currentRole());
    }

    /** 403 {@code feature_not_entitled} (with {@code availableIn}) if the plan does not include the feature. */
    public void requireFeature(String feature) {
        guard.requireFeature(feature);
    }

    public boolean hasFeature(String feature) {
        return guard.hasFeature(feature);
    }

    public AccessView view() {
        Role role = currentRole();
        Entitlements current = guard.current();
        boolean canWrite = current.accessLevel().canWrite();
        Map<SettingsSection, SectionAccess> sections = new LinkedHashMap<>();
        for (SettingsSection section : SettingsSection.values()) {
            Reason reason = !section.editableBy(role) ? Reason.ROLE : !canWrite ? Reason.SUBSCRIPTION : null;
            sections.put(section, new SectionAccess(reason == null, reason));
        }
        Map<ModuleArea, SectionAccess> modules = new LinkedHashMap<>();
        for (ModuleArea module : ModuleArea.values()) {
            Reason reason = !module.editableBy(role) ? Reason.ROLE : !canWrite ? Reason.SUBSCRIPTION : null;
            modules.put(module, new SectionAccess(reason == null, reason));
        }
        Map<String, FeatureAccess> features = new LinkedHashMap<>();
        for (String key : FmsFeatures.SETTINGS) {
            FeatureKey feature = FeatureKey.of(key);
            features.put(key, new FeatureAccess(current.hasFeature(feature),
                    entitlements.plansIncluding(feature).stream().map(PlanCode::value).toList()));
        }
        return new AccessView(role.name(), canWrite, sections, modules, features);
    }

    private static Role currentRole() {
        return AuthenticatedUser.current().role();
    }
}
