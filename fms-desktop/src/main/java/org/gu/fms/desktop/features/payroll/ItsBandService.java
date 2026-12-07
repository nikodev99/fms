package org.gu.fms.desktop.features.payroll;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.platform.audit.AuditLog;
import org.gu.fms.desktop.platform.db.TransactionManager;
import org.gu.fms.desktop.platform.services.AuditedCrudService;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.payroll.ItsBand;
import org.gu.fms.domain.payroll.ItsBandRules;
import org.gu.fms.domain.payroll.ItsScale;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Tranches du barème ITS, regroupées par date d'effet. Chaque modification d'une tranche est contrôlée
 * sur le barème complet de sa date d'effet, sauf la tranche « sans limite » manquante pendant la saisie
 * d'un nouveau barème (le barème est alors signalé incomplet, voir {@link #completeness()}).
 */
@Singleton
public final class ItsBandService extends AuditedCrudService<ItsBand> {

    private final ItsBandRepository bands;

    @Inject
    public ItsBandService(ItsBandRepository repository, TransactionManager tx, AuditLog audit, Clock clock,
                          AppSettings settings) {
        super(repository, tx, audit, clock, settings);
        this.bands = repository;
    }

    @Override
    protected String auditType() {
        return "its_band";
    }

    @Override
    protected ItsBand normalize(ItsBand b) {
        return b;
    }

    /** Règles partagées avec le SaaS : {@link ItsBandRules}. */
    @Override
    protected List<FieldError> validate(ItsBand b, LocalDate today) {
        return ItsBandRules.validate(b);
    }

    @Override
    protected void check(ItsBand b, ItsBand before, List<FieldError> errors) {
        if (b.effectiveFrom() != null) {
            errors.addAll(ItsBandRules.checkInScale(b, bands.findByEffectiveFrom(b.effectiveFrom())));
        }
    }

    @Override
    protected FieldError uniqueViolation(ItsBand b) {
        return FieldError.of("upTo", "its.band.duplicate");
    }

    /** Barèmes incomplets ou incohérents, par date d'effet (vide = tout est cohérent). */
    public List<LocalDate> completeness() {
        List<LocalDate> invalid = new ArrayList<>();
        bands.findAll().stream().map(ItsBand::effectiveFrom).distinct().forEach(day -> {
            if (!ItsScale.validate(bands.findByEffectiveFrom(day)).isEmpty()) {
                invalid.add(day);
            }
        });
        return invalid;
    }

    @Override
    protected Long idOf(ItsBand b) {
        return b.id();
    }

    @Override
    protected long versionOf(ItsBand b) {
        return b.version();
    }

    @Override
    protected ItsBand withIdentity(ItsBand b, long id, long version) {
        return b.withIdentity(id, version);
    }
}