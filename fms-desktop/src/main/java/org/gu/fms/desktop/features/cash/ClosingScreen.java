package org.gu.fms.desktop.features.cash;

import jakarta.inject.Inject;
import javafx.beans.binding.Bindings;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import org.gu.fms.domain.finance.ClosingPeriod;
import org.gu.fms.desktop.features.finance.ClosingRow;
import org.gu.fms.desktop.features.finance.ClosingService;
import org.gu.fms.desktop.platform.services.CrudService;
import org.gu.fms.desktop.platform.settings.AppSettings;
import org.gu.fms.desktop.platform.ui.Tone;
import org.gu.fms.desktop.platform.ui.crud.CrudContext;
import org.gu.fms.desktop.platform.ui.crud.CrudScreen;
import org.gu.fms.desktop.platform.ui.crud.EntityEditor;
import org.gu.fms.desktop.platform.ui.form.Form;
import org.gu.fms.desktop.platform.ui.form.MoneyInput;
import org.gu.fms.desktop.platform.ui.form.TextAreaInput;
import org.gu.fms.desktop.platform.ui.icon.AppIcon;
import org.gu.fms.desktop.platform.ui.icon.FmsIcon;
import org.gu.fms.desktop.platform.ui.kpi.KpiStrip;
import org.gu.fms.desktop.platform.ui.table.Badge;
import org.gu.fms.desktop.platform.ui.table.DataTable;
import org.gu.fms.desktop.platform.ui.view.DetailList;
import org.gu.fms.domain.finance.CashClosing;
import org.gu.fms.domain.finance.ClosingFigures;
import org.gu.fms.domain.finance.ClosingRules;
import org.gu.fms.domain.money.Money;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

/**
 * Caisse du jour › Clôture (instructions §4.5). Une ligne par compte : sa prochaine période à clôturer (jour, semaine
 * ou mois selon Paramètres), solde d'ouverture, entrées, sorties, virements, solde théorique. Le caissier saisit le
 * solde compté ; un écart est expliqué et passé en « Excédent / Manquant de caisse ». Les périodes se clôturent dans
 * l'ordre, à partir de la date de démarrage ; une période clôturée est verrouillée pour ce compte.
 */
public final class ClosingScreen extends CrudScreen<ClosingRow> {

    private final ClosingService closings;
    private final AppSettings settings;
    private KpiStrip.Kpi dueCount;
    private KpiStrip.Kpi lateCount;
    private KpiStrip.Kpi expectedTotal;

    @Inject
    public ClosingScreen(CrudContext ui, ClosingService closings, AppSettings settings) {
        this(ui, new Adapter(closings), closings, settings);
    }

    private ClosingScreen(CrudContext ui, Adapter adapter, ClosingService closings, AppSettings settings) {
        super(ui, adapter);
        this.closings = closings;
        this.settings = settings;
    }

    @Override
    protected List<ClosingRow> load() {
        return closings.rows();
    }

    @Override
    protected boolean canCreate() {
        return false;
    }

    @Override
    protected boolean canOpen(ClosingRow row) {
        return row.state() != ClosingRow.State.NOT_STARTED;
    }

    @Override
    protected Node summary() {
        KpiStrip strip = new KpiStrip();
        dueCount = strip.add(messages.get("closing.kpi.due"));
        lateCount = strip.add(messages.get("closing.kpi.late"));
        expectedTotal = strip.add(messages.get("closing.kpi.expected"));
        return strip;
    }

    @Override
    protected void loaded(List<ClosingRow> items) {
        var c = settings.currency();
        long due = items.stream().filter(ClosingRow::due).count();
        int late = items.stream().mapToInt(ClosingRow::late).sum();
        long expected = items.stream().filter(r -> r.figures() != null).mapToLong(r -> r.figures().expected().minor()).sum();
        dueCount.set(Long.toString(due), messages.get("closing.kpi.due.caption", items.size()),
                due == 0 ? Tone.SUCCESS : Tone.WARNING);
        lateCount.set(Integer.toString(late), messages.get("closing.kpi.late.caption"),
                late == 0 ? Tone.NEUTRAL : Tone.DANGER);
        expectedTotal.set(ui.formats().money(Money.of(expected, c)), messages.get("closing.kpi.expected.caption"),
                Tone.NEUTRAL);
    }

    /** « 25/11/2026 » pour une journée, « du 01/11/2026 au 30/11/2026 » sinon. */
    private String periodText(ClosingPeriod p) {
        return p.singleDay() ? ui.formats().date(p.end())
                : messages.get("closing.period", ui.formats().date(p.start()), ui.formats().date(p.end()));
    }

    private String periodText(CashClosing c) {
        return periodText(new ClosingPeriod(c.periodStart() == null ? c.date() : c.periodStart(), c.date()));
    }

    @Override
    protected String title() {
        return messages.get("cash.tab.closing");
    }

    @Override
    protected String countText(int visible, int total) {
        return messages.get("closing.count", visible);
    }

    /** Clôturer est définitif pour la période : confirmation avant d'enregistrer. */
    @Override
    protected CompletableFuture<Boolean> beforeSave(ClosingRow row, boolean creating) {
        Money expected = row.figures().expected();
        Money difference = row.actual() == null ? null : row.actual().minus(expected);
        return ui.dialogs().confirm(messages.get("closing.confirm.title", row.account().name()),
                messages.get("closing.confirm.text", periodText(row.period()), ui.formats().money(row.actual()),
                        difference == null ? "" : ui.formats().money(difference)),
                messages.get("closing.close"), Tone.WARNING);
    }

    @Override
    protected String createLabel() {
        return messages.get("closing.close");
    }

    @Override
    protected AppIcon icon() {
        return AppIcon.LOCK;
    }

    @Override
    protected String emptyTitle() {
        return messages.get("closing.empty.title");
    }

    @Override
    protected String emptyText() {
        return messages.get("closing.empty.text");
    }

    @Override
    protected String hint() {
        return messages.get("closing.hint");
    }

    @Override
    protected void configureTable(DataTable<ClosingRow> table) {
        table.textColumn(messages.get("closing.account"), r -> r.account().name(), 160).setMinWidth(120);
        table.textColumn(messages.get("closing.periodColumn"), r -> r.period() == null ? "—" : periodText(r.period()),
                190).setMinWidth(110);
        table.moneyColumn(messages.get("closing.opening"), r -> r.figures() == null ? null : r.figures().opening(), 120);
        table.moneyColumn(messages.get("closing.inflows"), r -> r.figures() == null ? null : r.figures().inflows(), 110);
        table.moneyColumn(messages.get("closing.outflows"), r -> r.figures() == null ? null : r.figures().outflows(),
                110);
        table.moneyColumn(messages.get("closing.transfers"), r -> r.figures() == null ? null
                : r.figures().transfersIn().minus(r.figures().transfersOut()), 110);
        table.moneyColumn(messages.get("closing.expected"), r -> r.figures() == null ? null : r.figures().expected(),
                120);
        table.textColumn(messages.get("closing.lastClosing"), r -> r.last() == null ? "—" : periodText(r.last()), 170);
        table.badgeColumn(messages.get("common.state"), this::state, 150).setMinWidth(130);
        table.searchBy(r -> r.account().name());
    }

    private Badge state(ClosingRow r) {
        return switch (r.state()) {
            case NOT_STARTED -> new Badge(messages.get("closing.state.notStarted"), Tone.DANGER);
            case RUNNING -> new Badge(messages.get("closing.state.running"), Tone.NEUTRAL);
            case DUE -> r.late() > 0
                    ? new Badge(messages.get("closing.state.late", r.late()), Tone.DANGER)
                    : new Badge(messages.get("closing.state.due"), Tone.WARNING);
        };
    }

    @Override
    protected EntityEditor<ClosingRow> createEditor(ClosingRow existing) {
        return existing.due() ? new Editor(existing) : new Detail(existing);
    }

    @Override
    protected List<Button> editorActions(ClosingRow existing) {
        if (existing.last() == null) {
            return List.of();
        }
        CashClosing last = existing.last();
        Button reopen = new Button(messages.get("closing.reopen"), new FmsIcon(AppIcon.UNLOCK, 16));
        reopen.getStyleClass().add("danger");
        reopen.setOnAction(e -> closeEditor().thenAccept(closed -> {
            if (closed) {
                ui.dialogs().reason(messages.get("closing.reopen.title"),
                                messages.get("closing.reopen.text", existing.account().name(), periodText(last)),
                                messages.get("common.reason"), messages.get("closing.reopen"), Tone.DANGER)
                        .thenAccept(reason -> reason.ifPresent(r -> ui.run(
                                () -> closings.reopen(last.id(), r),
                                c -> messages.get("closing.reopened"), c -> refresh())));
            }
        }));
        return List.of(reopen);
    }

    @Override
    protected String savedMessage(ClosingRow saved, boolean created) {
        return messages.get("closing.done", saved.account().name(), periodText(saved.period()));
    }

    @Override
    protected Object identityOf(ClosingRow r) {
        return r.account().id();
    }

    /** Enregistrement d'une clôture depuis le tiroir. */
    private static final class Adapter implements CrudService<ClosingRow> {
        private final ClosingService closings;

        Adapter(ClosingService closings) {
            this.closings = closings;
        }

        @Override
        public List<ClosingRow> findAll() {
            return List.of();
        }

        @Override
        public ClosingRow save(ClosingRow row) {
            CashClosing saved = closings.close(row.account().id(), row.period().end(), row.actual(), row.explanation());
            return new ClosingRow(row.account(), row.period(), row.figures(), saved, row.state(), 0, null, null);
        }
    }

    private DetailList figures(ClosingFigures f) {
        DetailList d = new DetailList(messages.get("closing.figures"));
        d.add(messages.get("closing.opening.long"), ui.formats().money(f.opening()));
        d.add(messages.get("closing.inflows"), "+ " + ui.formats().money(f.inflows()));
        d.add(messages.get("closing.outflows"), "− " + ui.formats().money(f.outflows()));
        if (f.transfersIn().isPositive()) {
            d.add(messages.get("closing.transfersIn"), "+ " + ui.formats().money(f.transfersIn()));
        }
        if (f.transfersOut().isPositive()) {
            d.add(messages.get("closing.transfersOut"), "− " + ui.formats().money(f.transfersOut()));
        }
        d.total(messages.get("closing.expected"), ui.formats().money(f.expected()));
        return d;
    }

    private final class Editor implements EntityEditor<ClosingRow> {
        private final ClosingRow row;
        private final Form form = ui.forms().create();
        private final MoneyInput actual;
        private final TextAreaInput explanation;

        Editor(ClosingRow row) {
            this.row = row;
            actual = form.money("actual", messages.get("closing.actual.long")).required().span(2);
            if (row.account().overdraftAllowed()) {
                actual.allowNegative();
            }
            explanation = form.textArea("explanation", messages.get("closing.explanation"))
                    .maxLength(ClosingRules.EXPLANATION_MAX).rows(2).span(2)
                    .help(messages.get("closing.explanation.help"));
            Money expected = row.figures().expected();
            explanation.requiredWhen(() -> actual.getValue() != null && !Objects.equals(actual.getValue(), expected));
            explanation.shownWhen(Bindings.createBooleanBinding(
                    () -> actual.getValue() != null && !Objects.equals(actual.getValue(), expected),
                    actual.valueProperty()));
            actual.valueProperty().addListener((obs, o, v) -> actual.help(v == null ? null
                    : messages.get("closing.differencePreview", ui.formats().money(v.minus(expected)))));
            actual.setValue(expected);
        }

        @Override
        public String title() {
            return messages.get("closing.editor.title", row.account().name());
        }

        @Override
        public String subtitle() {
            return periodText(row.period());
        }

        @Override
        public Node header() {
            DetailList d = figures(row.figures());
            if (row.late() > 0) {
                d.add(messages.get("common.state"), messages.get("closing.lateText", row.late()), Tone.DANGER);
            }
            return d;
        }

        @Override
        public String saveLabel() {
            return messages.get("closing.close");
        }

        @Override
        public Form form() {
            return form;
        }

        @Override
        public ClosingRow toEntity() {
            return row.withInput(actual.getValue(), explanation.getValue());
        }
    }

    private final class Detail implements EntityEditor<ClosingRow> {
        private final ClosingRow row;

        Detail(ClosingRow row) {
            this.row = row;
        }

        @Override
        public String title() {
            return messages.get("closing.detail.title", row.account().name());
        }

        @Override
        public String subtitle() {
            return messages.get("closing.running.subtitle", periodText(row.period()));
        }

        @Override
        public Node header() {
            VBox box = new VBox(14);
            if (row.figures() != null) {
                DetailList d = figures(row.figures());
                d.add(messages.get("common.state"), messages.get("closing.running.text",
                        ui.formats().date(row.period().end())), Tone.INFO);
                box.getChildren().add(d);
            }
            CashClosing c = row.last();
            if (c != null) {
                DetailList d = new DetailList(messages.get("closing.lastClosing.title", periodText(c)));
                d.add(messages.get("closing.expected"), ui.formats().money(c.expected()));
                d.add(messages.get("closing.actual.long"), ui.formats().money(c.actual()));
                d.add(messages.get("closing.difference"), ui.formats().money(c.difference()),
                        c.difference().isZero() ? Tone.SUCCESS : Tone.DANGER);
                d.add(messages.get("closing.explanation"), c.explanation());
                d.add(messages.get("closing.cashier"), c.cashier() + " — " + ui.formats().dateTime(c.closedAt()));
                box.getChildren().add(d);
            }
            return box;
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
        public ClosingRow toEntity() {
            return row;
        }
    }
}
