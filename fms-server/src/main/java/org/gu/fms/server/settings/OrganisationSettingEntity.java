package org.gu.fms.server.settings;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;

/**
 * One simple setting of an organisation (desktop table {@code app_setting}: key → text). Written only through
 * {@link SettingsStore}, which keeps the keys of one form on the same version.
 */
@Entity
@Table(name = "organisation_setting")
public class OrganisationSettingEntity {

    @Embeddable
    public record Key(@Column(name = "organisation_id") Long organisationId,
                      @Column(name = "setting_key", length = 80) String key) implements Serializable {
    }

    @EmbeddedId
    private Key id;

    @Column(columnDefinition = "text")
    private String value;

    @Column(nullable = false)
    private long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OrganisationSettingEntity() {
    }

    public OrganisationSettingEntity(long organisationId, String key) {
        this.id = new Key(organisationId, key);
    }

    void write(String newValue, long newVersion, Instant now) {
        value = newValue;
        version = newVersion;
        updatedAt = now;
    }

    public String getKey() { return id.key(); }
    public String getValue() { return value; }
    public long getVersion() { return version; }
}
