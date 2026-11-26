package org.gu.fms.desktop.features.opening;

import jakarta.inject.Inject;
import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.Button;
import org.gu.fms.desktop.features.driver.DriverRepository;
import org.gu.fms.desktop.features.settings.OperationsService;
import org.gu.fms.desktop.features.vehicle.VehicleRepository;
import org.gu.fms.desktop.platform.session.UserSession;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.desktop.platform.ui.Tone;
import org.gu.fms.desktop.platform.ui.crud.CrudContext;
import org.gu.fms.desktop.platform.ui.crud.CrudScreen;
import org.gu.fms.desktop.platform.ui.crud.EntityEditor;
import org.gu.fms.desktop.platform.ui.form.*;
import org.gu.fms.desktop.platform.ui.icon.AppIcon;
import org.gu.fms.desktop.platform.ui.icon.FmsIcon;
import org.gu.fms.desktop.platform.ui.kpi.KpiStrip;
import org.gu.fms.desktop.platform.ui.table.Badge;
import org.gu.fms.desktop.platform.ui.table.DataTable;
import org.gu.fms.desktop.platform.ui.view.DetailList;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.finance.OperationsSettings;
import org.gu.fms.domain.money.Money;
import org.gu.fms.domain.opening.OpeningEntry;
import org.gu.fms.domain.opening.OpeningKind;
import org.gu.fms.domain.opening.OpeningRules;
import org.gu.fms.domain.opening.OpeningStatus;
import org.gu.fms.domain.vehicle.Vehicle;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Paramètres › Reprises d'ouverture : ce qui existait à la date de démarrage (dettes, avances et cautions des
 * chauffeurs, réparations des véhicules). Rien n'est déduit : chaque montant est saisi avec son justificatif en libellé.
 * Les échéances d'emprunt réglées avant le démarrage se reprennent dans Finances › Emprunts.
 */
public final class OpeningsScreen extends CrudScreen<OpeningEntry> {

    private final OpeningService service;
    private final OperationsService operations;
    private final DriverRepository drivers;
    private final VehicleRepository vehicles;
    private final UserSession session;
    private final AppSettings settings;
    private final KpiStrip kpis = new KpiStrip();
    private final KpiStrip.Kpi kStart;
    private final KpiStrip.Kpi kDrivers;
    private final KpiStrip.Kpi kDeposits;
    private final KpiStrip.Kpi kRepairs;
    private volatile Map<Long, Driver> driverById = Map.of();
    private volatile Map<Long, Vehicle> vehicleById = Map.of();
    private volatile OperationsSettings ops = new OperationsSettings(null, null);

    @Inject
    public OpeningsScreen(CrudContext ui, OpeningService service, OperationsService operations,
                          DriverRepository drivers, VehicleRepository vehicles, UserSession session,
                          AppSettings settings) {
        super(ui, service);
        this.service = service;
        this.operations = operations;
        this.drivers = drivers;
        this.vehicles = vehicles;
        this.session = session;
        this.settings = settings;
        kStart = kpis.add(messages.get("openings.kpi.start"));
        kDrivers = kpis.add(messages.get("openings.kpi.drivers"));
        kDeposits = kpis.add(messages.get("openings.kpi.deposits"));
        kRepairs = kpis.add(messages.get("openings.kpi.repairs"));
    }

    @Override
    protected void prepare() {
        driverById = drivers.findAll().stream().collect(Collectors.toMap(Driver::id, Function.identity()));
        vehicleById = vehicles.findAll().stream().collect(Collectors.toMap(Vehicle::id, Function.identity()));
        ops = operations.load();
    }

    @Override
    protected boolean canCreate() {
        return session.isOwner();
    }

    @Override
    protected void loaded(List<OpeningEntry> items) {
        Map<OpeningKind, Long> sums = new EnumMap<>(OpeningKind.class);
        for (OpeningEntry e : items) {
            if (e.isValid()) {
                sums.merge(e.kind(), e.amount().minor(), Long::sum);
            }
        }
        long driverDebts = sums.getOrDefault(OpeningKind.SHORTAGE, 0L) + sums.getOrDefault(OpeningKind.OTHER_DEBT, 0L)
                + sums.getOrDefault(OpeningKind.ADVANCE, 0L);
        if (ops.started()) {
            YearMonth first = ops.firstPayrollMonth();
            kStart.set(ui.formats().date(ops.startDate()), messages.get("openings.kpi.start.caption",
                    first.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH))), Tone.NEUTRAL);
        } else {
            kStart.set(messages.get("openings.kpi.start.none"), messages.get("openings.kpi.start.noneCaption"),
                    Tone.DANGER);
        }
        kDrivers.set(ui.formats().money(money(driverDebts)), messages.get("openings.kpi.drivers.caption"), Tone.NEUTRAL);
        kDeposits.set(ui.formats().money(money(sums.getOrDefault(OpeningKind.DEPOSIT, 0L))),
                messages.get("openings.kpi.deposits.caption"), Tone.NEUTRAL);
        kRepairs.set(ui.formats().money(money(sums.getOrDefault(OpeningKind.REPAIRS, 0L))),
                messages.get("openings.kpi.repairs.caption"), Tone.NEUTRAL);
    }

    private Money money(long minor) {
        return Money.of(minor, settings.currency());
    }

    @Override
    protected Node summary() {
        return kpis;
    }

    @Override
    protected String title() {
        return messages.get("settings.openings");
    }

    @Override
    protected String countText(int visible, int total) {
        return visible == total ? messages.get("openings.count", total)
                : messages.get("openings.countFiltered", visible, total);
    }

    @Override
    protected String hint() {
        return messages.get("openings.hint");
    }

    @Override
    protected String createLabel() {
        return messages.get("opening.create");
    }

    @Override
    protected AppIcon icon() {
        return AppIcon.OPENING;
    }

    @Override
    protected String emptyTitle() {
        return messages.get("openings.empty.title");
    }

    @Override
    protected String emptyText() {
        return messages.get("openings.empty.text");
    }

    private String subject(OpeningEntry e) {
        if (e.kind() == OpeningKind.REPAIRS) {
            Vehicle v = e.vehicleId() == null ? null : vehicleById.get(e.vehicleId());
            return v == null ? "" : v.displayName();
        }
        Driver d = e.driverId() == null ? null : driverById.get(e.driverId());
        return d == null ? "" : d.displayName();
    }

    private Badge state(OpeningEntry e) {
        return e.status() == OpeningStatus.VALID ? new Badge(messages.get("opening.state.valid"), Tone.SUCCESS)
                : new Badge(messages.get("opening.state.cancelled"), Tone.NEUTRAL);
    }

    @Override
    protected void configureTable(DataTable<OpeningEntry> table) {
        table.textColumn(messages.get("opening.kind"), e -> messages.label(e.kind()), 170).setMinWidth(130);
        table.textColumn(messages.get("opening.subject"), this::subject, 200).setMinWidth(140);
        table.moneyColumn(messages.get("opening.amount"), OpeningEntry::amount, 130);
        table.textColumn(messages.get("opening.label"), OpeningEntry::label, 260);
        table.textColumn(messages.get("common.recordedBy"), OpeningEntry::userName, 150);
        table.badgeColumn(messages.get("common.state"), this::state, 110);
        table.searchBy(e -> messages.label(e.kind()) + " " + subject(e) + " " + e.label());
    }

    /** Une reprise modifie des soldes : confirmation. */
    @Override
    protected CompletableFuture<Boolean> beforeSave(OpeningEntry e, boolean creating) {
        return ui.dialogs().confirm(messages.get("confirm.important.title"), messages.get("opening.confirm",
                messages.label(e.kind()), ui.formats().money(e.amount()), subject(e),
                ops.started() ? ui.formats().date(ops.startDate()) : "—"), messages.get("action.confirm"), Tone.WARNING);
    }

    @Override
    protected EntityEditor<OpeningEntry> createEditor(OpeningEntry existing) {
        return existing == null ? new Editor() : new Detail(existing);
    }

    @Override
    protected List<Button> editorActions(OpeningEntry e) {
        if (!e.isValid() || !canCreate()) {
            return List.of();
        }
        Button cancel = new Button(messages.get("opening.cancel"), new FmsIcon(AppIcon.CANCEL, 16));
        cancel.getStyleClass().add("danger");
        cancel.setOnAction(x -> closeEditor().thenAccept(closed -> {
            if (closed) {
                ui.dialogs().reason(messages.get("opening.cancel.title"), messages.get("opening.cancel.text",
                                        messages.label(e.kind()), ui.formats().money(e.amount()), subject(e)),
                                messages.get("common.reason"), messages.get("opening.cancel"), Tone.DANGER)
                        .thenAccept(r -> r.ifPresent(reason -> ui.run(() -> service.cancel(e.id(), reason),
                                y -> messages.get("opening.cancelled"), y -> refresh())));
            }
        }));
        return List.of(cancel);
    }

    @Override
    protected String savedMessage(OpeningEntry saved, boolean created) {
        return messages.get("opening.saved", messages.label(saved.kind()), ui.formats().money(saved.amount()));
    }

    @Override
    protected Object identityOf(OpeningEntry e) {
        return e.id();
    }

    private final class Editor implements EntityEditor<OpeningEntry> {
        private final Form form = ui.forms().create();
        private final ChoiceInput<OpeningKind> kind;
        private final ChoiceInput<Driver> driver;
        private final ChoiceInput<Vehicle> vehicle;
        private final MoneyInput amount;
        private final TextInput label;

        Editor() {
            kind = form.choice("kind", messages.get("opening.kind"), List.of(OpeningKind.values()), messages::label)
                    .required().span(2);
            driver = form.choice("driverId", messages.get("opening.driver"),
                    driverById.values().stream().sorted(java.util.Comparator.comparing(Driver::displayName)).toList(),
                    Driver::displayName).span(2);
            vehicle = form.choice("vehicleId", messages.get("opening.vehicle"),
                    vehicleById.values().stream().sorted(java.util.Comparator.comparing(Vehicle::registration))
                            .toList(), Vehicle::displayName).span(2);
            amount = form.money("amount", messages.get("opening.amount")).required()
                    .rule(Rules.that(Money::isPositive, "validation.positive"));
            label = form.text("label", messages.get("opening.label")).required().maxLength(OpeningRules.LABEL_MAX)
                    .span(2).help(messages.get("opening.label.help"));
            driver.shownWhen(Bindings.createBooleanBinding(() -> kind.getValue() == null || kind.getValue().forDriver(),
                    kind.valueProperty()));
            vehicle.shownWhen(Bindings.createBooleanBinding(() -> kind.getValue() == OpeningKind.REPAIRS,
                    kind.valueProperty()));
            driver.requiredWhen(() -> kind.getValue() != null && kind.getValue().forDriver());
            vehicle.requiredWhen(() -> kind.getValue() == OpeningKind.REPAIRS);
            kind.valueProperty().addListener((obs, o, k) -> kind.help(k == null ? null
                    : messages.get("opening.kind.help." + k.name())));
            kind.setValue(OpeningKind.SHORTAGE);
        }

        @Override
        public String title() {
            return messages.get("opening.create");
        }

        @Override
        public String subtitle() {
            return ops.started() ? messages.get("opening.create.subtitle", ui.formats().date(ops.startDate()))
                    : messages.get("opening.noStartDate");
        }

        @Override
        public Form form() {
            return form;
        }

        @Override
        public OpeningEntry toEntity() {
            OpeningKind k = kind.getValue();
            return new OpeningEntry(null, 0, k, ops.startDate(),
                    driver.getValue() == null ? null : driver.getValue().id(),
                    vehicle.getValue() == null ? null : vehicle.getValue().id(), amount.getValue(), label.getValue(),
                    OpeningStatus.VALID, null, null, null);
        }
    }

    private final class Detail implements EntityEditor<OpeningEntry> {
        private final OpeningEntry e;

        Detail(OpeningEntry e) {
            this.e = e;
        }

        @Override
        public String title() {
            return messages.label(e.kind());
        }

        @Override
        public String subtitle() {
            return subject(e);
        }

        @Override
        public Node header() {
            DetailList d = new DetailList();
            d.add(messages.get("opening.date"), ui.formats().date(e.date()));
            d.add(messages.get("opening.amount"), ui.formats().money(e.amount()));
            d.add(messages.get("opening.label"), e.label());
            d.add(messages.get("opening.effect"), messages.get("opening.effect." + e.kind().name()));
            d.add(messages.get("common.recordedBy"), e.userName() + " — " + ui.formats().dateTime(e.recordedAt()));
            d.add(messages.get("common.state"), state(e).text(), state(e).tone());
            if (e.cancelReason() != null) {
                d.add(messages.get("common.reason"), e.cancelReason());
            }
            return d;
        }

        @Override
        public boolean readOnly() {
            return true;
        }

        @Override
        public Form form() {
            return null;
        }

        @Override
        public OpeningEntry toEntity() {
            return e;
        }
    }
}
