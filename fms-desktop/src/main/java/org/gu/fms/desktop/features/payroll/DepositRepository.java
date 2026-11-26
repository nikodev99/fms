package org.gu.fms.desktop.features.payroll;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.platform.db.Jdbc;
import org.gu.fms.desktop.platform.db.RowMapper;
import org.gu.fms.desktop.platform.repository.JdbcRepository;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.driver.DepositKind;
import org.gu.fms.domain.driver.DepositMovement;
import org.gu.fms.domain.money.Money;

import java.time.Clock;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Cautions des chauffeurs : insertion seule ; la caution détenue est la somme des mouvements. */
@Singleton
public final class DepositRepository extends JdbcRepository<DepositMovement> {

    private final AppSettings settings;

    @Inject
    public DepositRepository(Jdbc jdbc, Clock clock, AppSettings settings) {
        super(jdbc, clock);
        this.settings = settings;
    }

    @Override
    protected String table() {
        return "driver_deposit";
    }

    @Override
    protected String defaultOrder() {
        return "entry_date DESC, id DESC";
    }

    @Override
    protected RowMapper<DepositMovement> mapper() {
        return row -> new DepositMovement(row.longValue("id"), row.longValue("version"), row.longValue("driver_id"),
                row.localDate("entry_date"), row.instant("recorded_at"), row.enumValue("kind", DepositKind.class),
                row.money("amount", settings.currency()), row.longOrNull("transaction_id"),
                row.string("applied_to") == null ? null : row.enumValue("applied_to", LedgerRubric.class),
                row.longOrNull("opening_id"), row.longOrNull("reversal_of_id"), row.string("label"),
                row.string("user_name"));
    }

    @Override
    protected Long idOf(DepositMovement e) {
        return e.id();
    }

    @Override
    protected long versionOf(DepositMovement e) {
        return e.version();
    }

    @Override
    protected Map<String, Object> columnsOf(DepositMovement e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("driver_id", e.driverId());
        m.put("entry_date", e.date());
        m.put("recorded_at", e.recordedAt());
        m.put("kind", e.kind());
        m.put("amount", e.amount());
        m.put("transaction_id", e.transactionId());
        m.put("applied_to", e.appliedTo());
        m.put("opening_id", e.openingId());
        m.put("reversal_of_id", e.reversalOfId());
        m.put("label", e.label());
        m.put("user_name", e.userName());
        return m;
    }

    public Money held(long driverId) {
        return Money.of(jdbc.queryLong("SELECT COALESCE(SUM(amount), 0) FROM driver_deposit WHERE driver_id = ?",
                driverId), settings.currency());
    }

    /** Caution détenue par chauffeur (chauffeurs ayant au moins un mouvement). */
    public Map<Long, Money> heldByDriver() {
        Map<Long, Money> result = new HashMap<>();
        jdbc.query("SELECT driver_id, SUM(amount) AS total FROM driver_deposit GROUP BY driver_id", row -> {
            result.put(row.longValue("driver_id"), Money.of(row.longValue("total"), settings.currency()));
            return null;
        });
        return result;
    }

    public List<DepositMovement> findForDriver(long driverId) {
        return jdbc.query("SELECT * FROM driver_deposit WHERE driver_id = ? ORDER BY " + defaultOrder(), mapper(),
                driverId);
    }

    public Optional<DepositMovement> findByTransaction(long transactionId) {
        return jdbc.queryOne("SELECT * FROM driver_deposit WHERE transaction_id = ?", mapper(), transactionId);
    }

    public Optional<DepositMovement> findByOpening(long openingId) {
        return jdbc.queryOne("SELECT * FROM driver_deposit WHERE opening_id = ? AND reversal_of_id IS NULL", mapper(),
                openingId);
    }

    public boolean isReversed(long movementId) {
        return jdbc.exists("SELECT 1 FROM driver_deposit WHERE reversal_of_id = ?", movementId);
    }
}
