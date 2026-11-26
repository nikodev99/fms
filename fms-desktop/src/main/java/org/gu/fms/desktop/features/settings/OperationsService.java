package org.gu.fms.desktop.features.settings;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.platform.db.Jdbc;
import org.gu.fms.desktop.platform.format.Formats;
import org.gu.fms.desktop.platform.session.UserSession;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.desktop.platform.settings.SettingsStore;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.ClosingFrequency;
import org.gu.fms.domain.finance.OperationsSettings;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Date de démarrage et fréquence des clôtures (Paramètres › Démarrage et clôtures). Propriétaire seulement.
 *
 * La date de démarrage se choisit une fois : elle peut changer tant qu'aucune clôture n'existe, et jamais après la
 * première opération enregistrée (sinon des opérations se retrouveraient avant le démarrage). La fréquence des
 * clôtures change à tout moment ; elle vaut pour les périodes suivantes.
 */
@Singleton
public final class OperationsService {

    static final String START = "operations.startDate";
    static final String FREQUENCY = "closing.frequency";

    private final SettingsStore store;
    private final Jdbc jdbc;
    private final UserSession session;
    private final Clock clock;
    private final AppSettings settings;
    private final Formats formats;

    @Inject
    public OperationsService(SettingsStore store, Jdbc jdbc, UserSession session, Clock clock, AppSettings settings, Formats formats) {
        this.store = store;
        this.jdbc = jdbc;
        this.session = session;
        this.clock = clock;
        this.settings = settings;
        this.formats = formats;
    }

    public OperationsSettings load() {
        LocalDate start = store.get(START).map(LocalDate::parse).orElse(null);
        ClosingFrequency frequency = store.get(FREQUENCY).map(ClosingFrequency::valueOf).orElse(ClosingFrequency.DAY);
        return new OperationsSettings(start, frequency);
    }

    /**
     * Vrai si la date de démarrage est choisie et que des clôtures ou des reprises d'ouverture (datées de ce jour)
     * existent : elle est alors figée. Une base mise à jour depuis la v0.4 peut avoir des clôtures sans date de
     * démarrage : elle reste à choisir, au plus tard à la première opération ou clôture enregistrée.
     */
    public boolean startLocked() {
        return load().started() && (jdbc.exists("SELECT 1 FROM cash_closing")
                || jdbc.exists("SELECT 1 FROM opening_entry WHERE status = 'VALID'")
                || jdbc.exists("SELECT 1 FROM loan_instalment WHERE status = 'SETTLED_BEFORE_START'"));
    }

    /** Première date portée par une opération enregistrée (transaction, versement, point journalier, clôture), ou null. */
    public LocalDate firstRecordDate() {
        List<LocalDate> dates = jdbc.query("SELECT MIN(d) AS d FROM ("
                + " SELECT MIN(tx_date) AS d FROM financial_transaction"
                + " UNION ALL SELECT MIN(period_start) FROM cash_closing"
                + " UNION ALL SELECT MIN(entry_date) FROM collection_entry"
                + " UNION ALL SELECT MIN(point_date) FROM daily_point)", row -> row.localDate("d"));
        return dates.isEmpty() ? null : dates.get(0);
    }

    public OperationsSettings save(OperationsSettings next) {
        session.requireOwner();
        OperationsSettings current = load();
        List<FieldError> errors = new ArrayList<>();
        LocalDate today = LocalDate.ofInstant(clock.instant(), settings.zone());
        if (next.startDate() == null) {
            errors.add(FieldError.of("startDate", "validation.required"));
        } else if (!Objects.equals(next.startDate(), current.startDate())) {
            if (next.startDate().isAfter(today)) {
                errors.add(FieldError.of("startDate", "validation.notInFuture"));
            }
            if (startLocked()) {
                errors.add(FieldError.of("startDate", "operations.start.locked"));
            }
            LocalDate first = firstRecordDate();
            if (first != null && next.startDate().isAfter(first)) {
                errors.add(FieldError.of("startDate", "operations.start.afterRecords", formats.date(first)));
            }
        }
        if (next.frequency() == null) {
            errors.add(FieldError.of("frequency", "validation.required"));
        }
        ValidationException.throwIfAny(errors);
        Map<String, String> values = new LinkedHashMap<>();
        values.put(START, next.startDate().toString());
        values.put(FREQUENCY, next.frequency().name());
        store.putAll(values, null);
        return next;
    }
}
