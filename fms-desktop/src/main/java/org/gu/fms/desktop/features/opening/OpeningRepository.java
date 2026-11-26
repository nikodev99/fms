package org.gu.fms.desktop.features.opening;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import org.gu.fms.desktop.platform.db.Jdbc;
import org.gu.fms.desktop.platform.db.RowMapper;
import org.gu.fms.desktop.platform.repository.JdbcRepository;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.opening.OpeningEntry;
import org.gu.fms.domain.opening.OpeningKind;
import org.gu.fms.domain.opening.OpeningStatus;

import java.time.Clock;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reprises d'ouverture : insertion, puis annulation seulement. */
@Singleton
public final class OpeningRepository extends JdbcRepository<OpeningEntry> {

    private final AppSettings settings;

    @Inject
    public OpeningRepository(Jdbc jdbc, Clock clock, AppSettings settings) {
        super(jdbc, clock);
        this.settings = settings;
    }

    @Override
    protected String table() {
        return "opening_entry";
    }

    @Override
    protected String defaultOrder() {
        return "status DESC, kind, id";
    }

    @Override
    protected RowMapper<OpeningEntry> mapper() {
        return row -> new OpeningEntry(row.longValue("id"), row.longValue("version"),
                row.enumValue("kind", OpeningKind.class), row.localDate("entry_date"), row.longOrNull("driver_id"),
                row.longOrNull("vehicle_id"), row.money("amount", settings.currency()), row.string("label"),
                row.enumValue("status", OpeningStatus.class), row.string("cancel_reason"), row.string("user_name"),
                row.instant("recorded_at"));
    }

    @Override
    protected Long idOf(OpeningEntry e) {
        return e.id();
    }

    @Override
    protected long versionOf(OpeningEntry e) {
        return e.version();
    }

    @Override
    protected Map<String, Object> columnsOf(OpeningEntry e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", e.kind());
        m.put("entry_date", e.date());
        m.put("driver_id", e.driverId());
        m.put("vehicle_id", e.vehicleId());
        m.put("amount", e.amount());
        m.put("label", e.label());
        m.put("status", e.status());
        m.put("cancel_reason", e.cancelReason());
        m.put("user_name", e.userName());
        m.put("recorded_at", e.recordedAt());
        return m;
    }

    /** Réparations reprises (valides) par véhicule. */
    public Map<Long, Money> repairsByVehicle() {
        Map<Long, Money> result = new HashMap<>();
        jdbc.query("SELECT vehicle_id, SUM(amount) AS total FROM opening_entry"
                + " WHERE kind = 'REPAIRS' AND status = 'VALID' GROUP BY vehicle_id", row -> {
            result.put(row.longValue("vehicle_id"), Money.of(row.longValue("total"), settings.currency()));
            return null;
        });
        return result;
    }

    public boolean anyValid() {
        return jdbc.exists("SELECT 1 FROM opening_entry WHERE status = 'VALID'");
    }
}
