package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.company.CompanyProfile;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.files.ImageKind;
import org.gu.fms.server.platform.files.StoredFileEntity;
import org.gu.fms.server.platform.files.StoredFileRepository;
import org.gu.fms.server.settings.api.CompanyForm;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Settings › Company: identity printed on generated documents (desktop CompanyService, same keys "company.*").
 * The company name is also the organisation name shown in the application. The logo is a stored file (PNG or JPEG,
 * 2 MB at most), readable only through the application; "company.logoFile" holds its id.
 */
@Service
@Transactional(readOnly = true)
public class CompanyService extends SettingsFormService<CompanyProfile, CompanyForm> {

    public static final int LOGO_MAX_BYTES = 2 * 1024 * 1024;
    static final String LOGO_KEY = "company.logoFile";
    private static final List<String> TEXT_KEYS = List.of("company.name", "company.legalForm", "company.rccm",
            "company.niu", "company.address", "company.city", "company.phone", "company.email");

    private final StoredFileRepository files;
    private final AuditLog audit;
    private final Clock clock;

    public CompanyService(SettingsStore store, OrganizationService organisations, SettingsAccess access,
                          StoredFileRepository files, AuditLog audit, Clock clock) {
        super(store, organisations, access);
        this.files = files;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ logo

    /** The logo, if one is stored. Every member may read it (it is printed on the documents they generate). */
    public Optional<StoredFileEntity> logo() {
        OrganizationEntity org = organisations.current();
        return logoId(org).flatMap(id -> files.findByIdAndOrganisationId(id, org.getId()));
    }

    /** Stores a new logo and deletes the previous one. Refuses anything but PNG or JPEG, and more than 2 MB. */
    @Transactional
    public CompanyForm replaceLogo(byte[] content) {
        access.requireEdit(section());
        if (content == null || content.length == 0) {
            throw ValidationException.of(FieldError.of(null, "company.logo.format"));
        }
        if (content.length > LOGO_MAX_BYTES) {
            throw ValidationException.of(FieldError.of(null, "company.logo.tooLarge"));
        }
        ImageKind kind = ImageKind.detect(content)
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "company.logo.format")));
        OrganizationEntity org = organisations.current();
        StoredFileEntity stored = files.saveAndFlush(new StoredFileEntity(org.getId(), "logo." + kind.extension(),
                kind.contentType(), content, sha256(content), clock.instant()));
        setLogo(org, stored.getId());
        return get();
    }

    @Transactional
    public CompanyForm removeLogo() {
        access.requireEdit(section());
        OrganizationEntity org = organisations.current();
        setLogo(org, null);
        return get();
    }

    private void setLogo(OrganizationEntity org, Long fileId) {
        Optional<Long> previous = logoId(org);
        Map<String, String> values = new LinkedHashMap<>();
        values.put(LOGO_KEY, fileId == null ? null : fileId.toString());
        store.write(org.getId(), "company.logo", values, null);
        previous.filter(id -> !Objects.equals(id, fileId))
                .flatMap(id -> files.findByIdAndOrganisationId(id, org.getId()))
                .ifPresent(old -> {
                    files.delete(old);
                    audit.deleted("stored_file", old.getId(), Map.of("name", old.getName(), "sha256", old.getSha256()));
                });
    }

    private Optional<Long> logoId(OrganizationEntity org) {
        String value = store.read(org.getId(), List.of(LOGO_KEY)).get(LOGO_KEY);
        try {
            return value == null ? Optional.empty() : Optional.of(Long.valueOf(value));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    // ------------------------------------------------------------------ form

    @Override
    protected String name() {
        return "company";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.COMPANY;
    }

    /** The logo key is read with the form (to show whether a logo exists) but written only by the logo actions. */
    @Override
    protected List<String> keys() {
        return Stream.concat(TEXT_KEYS.stream(), Stream.of(LOGO_KEY)).toList();
    }

    /** Before the first save, the company name is the organisation name given at sign-up. */
    @Override
    protected CompanyProfile read(SettingsStore.Snapshot s, OrganizationEntity org) {
        String name = s.get("company.name") == null ? org.getName() : s.get("company.name");
        return new CompanyProfile(name, s.get("company.legalForm"), s.get("company.rccm"), s.get("company.niu"),
                s.get("company.address"), s.get("company.city"), s.get("company.phone"), s.get("company.email"),
                s.get(LOGO_KEY));
    }

    @Override
    protected Map<String, String> write(CompanyProfile p) {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("company.name", p.name());
        values.put("company.legalForm", p.legalForm());
        values.put("company.rccm", p.rccm());
        values.put("company.niu", p.niu());
        values.put("company.address", p.address());
        values.put("company.city", p.city());
        values.put("company.phone", p.phone());
        values.put("company.email", p.email());
        return values;
    }

    @Override
    protected CompanyProfile fromForm(CompanyForm f, OrganizationEntity org) {
        return new CompanyProfile(f.name(), f.legalForm(), f.rccm(), f.niu(), f.address(), f.city(), f.phone(),
                f.email(), null).normalize();
    }

    @Override
    protected CompanyForm toForm(CompanyProfile p, long version, OrganizationEntity org) {
        return new CompanyForm(version, p.name(), p.legalForm(), p.rccm(), p.niu(), p.address(), p.city(), p.phone(),
                p.email(), p.logoFile() != null);
    }

    @Override
    protected List<FieldError> validate(CompanyProfile p, CompanyProfile before, OrganizationEntity org) {
        return p.validate();
    }

    /** Keeps the organisation name equal to the company name (shown in the application and the e-mails). */
    @Override
    protected void afterWrite(CompanyProfile p, CompanyProfile before, OrganizationEntity org) {
        if (!Objects.equals(p.name(), org.getName())) {
            String previous = org.getName();
            org.rename(p.name(), clock.instant());
            audit.updated("organisation", org.getId(), Map.of("name", previous), Map.of("name", p.name()), "company");
        }
    }

    /** Re-reads the logo key: the form never carries it. */
    @Override
    @Transactional
    public CompanyForm save(CompanyForm form) {
        CompanyForm saved = super.save(form);
        return new CompanyForm(saved.version(), saved.name(), saved.legalForm(), saved.rccm(), saved.niu(),
                saved.address(), saved.city(), saved.phone(), saved.email(),
                logoId(organisations.current()).isPresent());
    }
}
