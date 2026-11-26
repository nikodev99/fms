package org.gu.fms.desktop.features.payroll;

import jakarta.inject.Inject;
import javafx.scene.Node;
import javafx.scene.control.Button;
import org.gu.fms.desktop.features.collection.DriverLedgerService;
import org.gu.fms.desktop.features.driver.DriverRepository;
import org.gu.fms.desktop.features.finance.AccountRepository;
import org.gu.fms.desktop.features.finance.ReversalService;
import org.gu.fms.desktop.features.finance.TransactionRepository;
import org.gu.fms.desktop.platform.services.CrudService;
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
import org.gu.fms.domain.collection.LedgerRubric;
import org.gu.fms.domain.driver.DepositKind;
import org.gu.fms.domain.driver.DepositMovement;
import org.gu.fms.domain.driver.Driver;
import org.gu.fms.domain.finance.FinancialAccount;
import org.gu.fms.domain.finance.FinancialTransaction;
import org.gu.fms.domain.finance.TransactionRules;
import org.gu.fms.domain.money.Money;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Paie › Cautions : caution reçue (entrée de trésorerie, dette envers le chauffeur, jamais une recette), restituée
 * (sortie), ou imputée sur une dette du chauffeur par le propriétaire (sans trésorerie). Les cautions déjà détenues à
 * la date de démarrage se saisissent dans Paramètres › Reprises d'ouverture.
 */
public final class DepositsScreen extends CrudScreen<DepositMovement> {

    private final DepositService deposits;
    private final ReversalService reversals;
    private final DriverRepository drivers;
    private final AccountRepository accounts;
    private final TransactionRepository transactions;
    private final DriverLedgerService ledger;
    private final AppSettings settings;
    private final Clock clock;
    private final KpiStrip kpis = new KpiStrip();
    private final KpiStrip.Kpi kHeld;
    private final KpiStrip.Kpi kAgreed;
    private volatile Map<Long, Driver> driverById = Map.of();
    private volatile Map<Long, FinancialAccount> accountById = Map.of();
    private volatile Map<Long, FinancialTransaction> txById = Map.of();
    private volatile Map<Long, Money> heldByDriver = Map.of();
    private volatile Set<Long> reversed = Set.of();

    @Inject
    public DepositsScreen(CrudContext ui, DepositService deposits, ReversalService reversals, DriverRepository drivers,
                          AccountRepository accounts, TransactionRepository transactions, DriverLedgerService ledger,
                          AppSettings settings, Clock clock) {
        this(ui, new Adapter(deposits), deposits, reversals, drivers, accounts, transactions, ledger, settings, clock);
    }

    private DepositsScreen(CrudContext ui, Adapter adapter, DepositService deposits, ReversalService reversals,
                           DriverRepository drivers, AccountRepository accounts, TransactionRepository transactions,
                           DriverLedgerService ledger, AppSettings settings, Clock clock) {
        super(ui, adapter);
        this.deposits = deposits;
        this.reversals = reversals;
        this.drivers = drivers;
        this.accounts = accounts;
        this.transactions = transactions;
        this.ledger = ledger;
        this.settings = settings;
        this.clock = clock;
        kHeld = kpis.add(messages.get("deposits.kpi.held"));
        kAgreed = kpis.add(messages.get("deposits.kpi.missing"));
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), settings.zone());
    }

    @Override
    protected void prepare() {
        driverById = drivers.findAll().stream().collect(Collectors.toMap(Driver::id, Function.identity()));
        accountById = accounts.findAll().stream().collect(Collectors.toMap(FinancialAccount::id, Function.identity()));
        heldByDriver = deposits.heldByDriver();
        List<DepositMovement> all = deposits.movements();
        Map<Long, FinancialTransaction> tx = new HashMap<>();
        Set<Long> done = new HashSet<>();
        for (DepositMovement m : all) {
            if (m.transactionId() != null) {
                transactions.findById(m.transactionId()).ifPresent(t -> tx.put(t.id(), t));
            }
            if (m.reversalOfId() != null) {
                done.add(m.reversalOfId());
            }
        }
        txById = tx;
        reversed = done;
    }

    @Override
    protected void loaded(List<DepositMovement> items) {
        Money zero = Money.zero(settings.currency());
        Money held = heldByDriver.values().stream().reduce(zero, Money::plus);
        long holders = heldByDriver.values().stream().filter(Money::isPositive).count();
        Money missing = zero;
        long shortCount = 0;
        for (Driver d : driverById.values()) {
            if (d.status().canBeAssigned() && d.depositAgreed() != null && d.depositAgreed().isPositive()) {
                Money gap = d.depositAgreed().minus(heldByDriver.getOrDefault(d.id(), zero));
                if (gap.isPositive()) {
                    missing = missing.plus(gap);
                    shortCount++;
                }
            }
        }
        kHeld.set(ui.formats().money(held), messages.get("deposits.kpi.held.caption", holders), Tone.NEUTRAL);
        kAgreed.set(ui.formats().money(missing), messages.get("deposits.kpi.missing.caption", shortCount),
                missing.isPositive() ? Tone.WARNING : Tone.SUCCESS);
    }

    @Override
    protected Node summary() {
        return kpis;
    }

    private String driverName(Long id) {
        Driver d = id == null ? null : driverById.get(id);
        return d == null ? "" : d.displayName();
    }

    private String account(DepositMovement m) {
        FinancialTransaction t = m.transactionId() == null ? null : txById.get(m.transactionId());
        FinancialAccount a = t == null ? null : accountById.get(t.accountId());
        return a == null ? "—" : a.name();
    }

    private List<FinancialAccount> activeAccounts() {
        return accountById.values().stream().filter(FinancialAccount::active).toList();
    }

    private Badge state(DepositMovement m) {
        if (m.isReversal()) {
            return new Badge(messages.get("deposit.state.reversal"), Tone.NEUTRAL);
        }
        if (reversed.contains(m.id())) {
            return new Badge(messages.get("deposit.state.cancelled"), Tone.NEUTRAL);
        }
        return new Badge(messages.get("deposit.state.valid"), Tone.SUCCESS);
    }

    @Override
    protected List<Button> headerActions() {
        Button giveBack = new Button(messages.get("deposit.giveBack"), new FmsIcon(AppIcon.PAY, 16));
        giveBack.getStyleClass().add("secondary");
        giveBack.setOnAction(e -> openGiveBack());
        Button apply = new Button(messages.get("deposit.apply"), new FmsIcon(AppIcon.LEDGER, 16));
        apply.getStyleClass().add("secondary");
        apply.setOnAction(e -> openApplication());
        return List.of(apply, giveBack);
    }

    @Override
    protected String title() {
        return messages.get("payroll.tab.deposits");
    }

    @Override
    protected String countText(int visible, int total) {
        return visible == total ? messages.get("deposits.count", total)
                : messages.get("deposits.countFiltered", visible, total);
    }

    @Override
    protected String createLabel() {
        return messages.get("deposit.receive");
    }

    @Override
    protected AppIcon icon() {
        return AppIcon.DEPOSIT;
    }

    @Override
    protected String emptyTitle() {
        return messages.get("deposits.empty.title");
    }

    @Override
    protected String emptyText() {
        return messages.get("deposits.empty.text");
    }

    @Override
    protected String hint() {
        return messages.get("deposits.hint");
    }

    /** Recevoir une caution fait entrer de l'argent : confirmation. */
    @Override
    protected CompletableFuture<Boolean> beforeSave(DepositMovement m, boolean creating) {
        return ui.dialogs().confirm(messages.get("confirm.receipt.title"), messages.get("deposit.receive.confirm",
                        ui.formats().money(m.amount()), driverName(m.driverId()),
                        accountById.containsKey(m.transactionId()) ? accountById.get(m.transactionId()).name() : "—"),
                messages.get("action.confirm"), Tone.WARNING);
    }

    @Override
    protected void configureTable(DataTable<DepositMovement> table) {
        table.dateColumn(messages.get("deposit.date"), DepositMovement::date, 100).setMinWidth(95);
        table.textColumn(messages.get("deposit.driver"), m -> driverName(m.driverId()), 190).setMinWidth(130);
        table.textColumn(messages.get("deposit.kind"), m -> messages.label(m.kind()), 150);
        table.moneyColumn(messages.get("deposit.amount"), DepositMovement::amount, 120);
        table.textColumn(messages.get("deposit.account"), this::account, 140);
        table.textColumn(messages.get("deposit.label"), DepositMovement::label, 240);
        table.badgeColumn(messages.get("common.state"), this::state, 120);
        table.searchBy(m -> driverName(m.driverId()) + " " + m.label() + " " + messages.label(m.kind()));
    }

    @Override
    protected EntityEditor<DepositMovement> createEditor(DepositMovement existing) {
        return existing == null ? new Editor() : new Detail(existing);
    }

    @Override
    protected List<Button> editorActions(DepositMovement m) {
        if (m.isReversal() || reversed.contains(m.id())) {
            return List.of();
        }
        if (m.transactionId() != null) {
            FinancialTransaction t = txById.get(m.transactionId());
            if (t == null || reversals.refusal(t) != null) {
                return List.of();
            }
            Button reverse = new Button(messages.get("transaction.reverse"), new FmsIcon(AppIcon.REVERSE, 16));
            reverse.getStyleClass().add("danger");
            reverse.setOnAction(e -> closeEditor().thenAccept(closed -> {
                if (closed) {
                    ui.dialogs().reason(messages.get("deposit.reverse.title"), messages.get("deposit.reverse.text"),
                                    messages.get("common.reason"), messages.get("transaction.reverse"), Tone.DANGER)
                            .thenAccept(r -> r.ifPresent(reason -> ui.run(() -> reversals.reverse(t.id(), reason),
                                    x -> messages.get("transaction.reversed"), x -> refresh())));
                }
            }));
            return List.of(reverse);
        }
        if (m.kind() == DepositKind.APPLIED) {
            Button cancel = new Button(messages.get("deposit.cancelApplication"), new FmsIcon(AppIcon.REVERSE, 16));
            cancel.getStyleClass().add("danger");
            cancel.setOnAction(e -> closeEditor().thenAccept(closed -> {
                if (closed) {
                    ui.dialogs().reason(messages.get("deposit.cancelApplication.title"),
                                    messages.get("deposit.cancelApplication.text"), messages.get("common.reason"),
                                    messages.get("deposit.cancelApplication"), Tone.DANGER)
                            .thenAccept(r -> r.ifPresent(reason -> ui.run(
                                    () -> deposits.cancelApplication(m.id(), reason),
                                    x -> messages.get("deposit.applicationCancelled"), x -> refresh())));
                }
            }));
            return List.of(cancel);
        }
        return List.of();
    }

    @Override
    protected String savedMessage(DepositMovement saved, boolean created) {
        return messages.get("deposit.received", ui.formats().money(saved.amount()), driverName(saved.driverId()));
    }

    @Override
    protected Object identityOf(DepositMovement m) {
        return m.id();
    }

    private void heldHelp(ChoiceInput<Driver> driver, MoneyInput amount) {
        driver.valueProperty().addListener((obs, o, d) -> {
            if (d != null) {
                ui.tasks().job(() -> deposits.held(d.id())).onSuccess(held ->
                        amount.help(messages.get("deposit.heldHelp", ui.formats().money(held)))).start();
            }
        });
    }

    /** Restitution : sortie de trésorerie, au plus la caution détenue. */
    private void openGiveBack() {
        Form form = ui.forms().create();
        LocalDate today = today();
        List<Driver> holders = driverById.values().stream()
                .filter(d -> heldByDriver.getOrDefault(d.id(), Money.zero(settings.currency())).isPositive()).toList();
        ChoiceInput<Driver> driver = form.choice("driverId", messages.get("deposit.driver"), holders,
                Driver::displayName).required().span(2);
        ChoiceInput<FinancialAccount> account = form.choice("accountId", messages.get("deposit.account"),
                activeAccounts(), FinancialAccount::name).required();
        DateInput date = form.date("date", messages.get("deposit.date")).required().rule(Rules.notAfter(() -> today));
        MoneyInput amount = form.money("amount", messages.get("deposit.amount")).required()
                .rule(Rules.that(Money::isPositive, "validation.positive"));
        TextInput label = form.text("label", messages.get("deposit.label")).maxLength(TransactionRules.LABEL_MAX).span(2);
        heldHelp(driver, amount);
        date.setValue(today);
        ui.<DepositMovement>formDrawer(messages.get("deposit.giveBack"))
                .subtitle(messages.get("deposit.giveBack.subtitle"))
                .form(form)
                .confirm(messages.get("confirm.payment.title"), () -> messages.get("deposit.giveBack.confirm",
                        ui.formats().money(amount.getValue()), driver.getValue().displayName(),
                        account.getValue().name()), messages.get("deposit.giveBack"))
                .onSave(() -> {
                    Long d = driver.getValue() == null ? null : driver.getValue().id();
                    Long a = account.getValue() == null ? null : account.getValue().id();
                    LocalDate day = date.getValue();
                    Money m = amount.getValue();
                    String l = label.getValue();
                    return () -> deposits.giveBack(d, a, day, m, l);
                })
                .onSuccess(m -> {
                    ui.toasts().success(messages.get("deposit.givenBack", ui.formats().money(m.amount().negate())));
                    refresh();
                })
                .open();
    }

    /** Imputation sur une dette (propriétaire) : sans trésorerie. */
    private void openApplication() {
        Form form = ui.forms().create();
        LocalDate today = today();
        List<Driver> holders = driverById.values().stream()
                .filter(d -> heldByDriver.getOrDefault(d.id(), Money.zero(settings.currency())).isPositive()).toList();
        ChoiceInput<Driver> driver = form.choice("driverId", messages.get("deposit.driver"), holders,
                Driver::displayName).required().span(2);
        ChoiceInput<LedgerRubric> rubric = form.choice("rubric", messages.get("deposit.appliedTo"),
                List.of(LedgerRubric.values()), messages::label).required();
        DateInput date = form.date("date", messages.get("deposit.date")).required().rule(Rules.notAfter(() -> today));
        MoneyInput amount = form.money("amount", messages.get("deposit.amount")).required()
                .rule(Rules.that(Money::isPositive, "validation.positive"));
        TextInput label = form.text("label", messages.get("deposit.label")).required()
                .maxLength(TransactionRules.LABEL_MAX).span(2).help(messages.get("deposit.apply.labelHelp"));
        Runnable help = () -> {
            Driver d = driver.getValue();
            LedgerRubric r = rubric.getValue();
            if (d != null) {
                ui.tasks().job(() -> new Money[] {deposits.held(d.id()),
                        r == null ? null : ledger.balance(d.id()).of(r)}).onSuccess(v -> amount.help(v[1] == null
                        ? messages.get("deposit.heldHelp", ui.formats().money(v[0]))
                        : messages.get("deposit.apply.help", ui.formats().money(v[0]), ui.formats().money(
                        v[1].isPositive() ? v[1] : Money.zero(settings.currency()))))).start();
            }
        };
        driver.valueProperty().addListener((obs, o, v) -> help.run());
        rubric.valueProperty().addListener((obs, o, v) -> help.run());
        date.setValue(today);
        rubric.setValue(LedgerRubric.SHORTAGE);
        ui.<DepositMovement>formDrawer(messages.get("deposit.apply"))
                .subtitle(messages.get("deposit.apply.subtitle"))
                .form(form)
                .confirm(messages.get("confirm.important.title"), () -> messages.get("deposit.apply.confirm",
                        ui.formats().money(amount.getValue()), driver.getValue().displayName(),
                        messages.label(rubric.getValue())), messages.get("deposit.apply"))
                .onSave(() -> {
                    Long d = driver.getValue() == null ? null : driver.getValue().id();
                    LedgerRubric r = rubric.getValue();
                    LocalDate day = date.getValue();
                    Money m = amount.getValue();
                    String l = label.getValue();
                    return () -> deposits.apply(d, r, day, m, l);
                })
                .onSuccess(m -> {
                    ui.toasts().success(messages.get("deposit.applied", ui.formats().money(m.amount().negate())));
                    refresh();
                })
                .open();
    }

    /**
     * Liste des mouvements et réception d'une caution.
     */
        private record Adapter(DepositService deposits) implements CrudService<DepositMovement> {

        @Override
            public List<DepositMovement> findAll() {
                return deposits.movements();
            }

            /**
             * {@code transactionId} porte ici le compte choisi (formulaire de réception).
             */
            @Override
            public DepositMovement save(DepositMovement m) {
                return deposits.receive(m.driverId(), m.transactionId(), m.date(), m.amount(), m.label());
            }
        }

    private final class Editor implements EntityEditor<DepositMovement> {
        private final Form form = ui.forms().create();
        private final ChoiceInput<Driver> driver;
        private final ChoiceInput<FinancialAccount> account;
        private final DateInput date;
        private final MoneyInput amount;
        private final TextInput label;

        Editor() {
            LocalDate today = today();
            driver = form.choice("driverId", messages.get("deposit.driver"),
                            driverById.values().stream().filter(d -> d.status().canBeAssigned()).toList(), Driver::displayName)
                    .required().span(2);
            account = form.choice("accountId", messages.get("deposit.account"), activeAccounts(),
                    FinancialAccount::name).required();
            date = form.date("date", messages.get("deposit.date")).required().rule(Rules.notAfter(() -> today));
            amount = form.money("amount", messages.get("deposit.amount")).required()
                    .rule(Rules.that(Money::isPositive, "validation.positive"));
            label = form.text("label", messages.get("deposit.label")).maxLength(TransactionRules.LABEL_MAX).span(2);
            driver.valueProperty().addListener((obs, o, d) -> {
                if (d != null && d.depositAgreed() != null && d.depositAgreed().isPositive()) {
                    Money held = heldByDriver.getOrDefault(d.id(), Money.zero(settings.currency()));
                    amount.help(messages.get("deposit.agreedHelp", ui.formats().money(d.depositAgreed()),
                            ui.formats().money(held)));
                }
            });
            date.setValue(today);
            activeAccounts().stream().findFirst().ifPresent(account::setValue);
        }

        @Override
        public String title() {
            return messages.get("deposit.receive");
        }

        @Override
        public String subtitle() {
            return messages.get("deposit.receive.subtitle");
        }

        @Override
        public Form form() {
            return form;
        }

        @Override
        public DepositMovement toEntity() {
            return new DepositMovement(null, 0, driver.getValue() == null ? null : driver.getValue().id(),
                    date.getValue(), null, DepositKind.RECEIVED, amount.getValue(),
                    account.getValue() == null ? null : account.getValue().id(), null, null, null, label.getValue(),
                    null);
        }
    }

    private final class Detail implements EntityEditor<DepositMovement> {
        private final DepositMovement m;

        Detail(DepositMovement m) {
            this.m = m;
        }

        @Override
        public String title() {
            return driverName(m.driverId());
        }

        @Override
        public String subtitle() {
            return messages.label(m.kind()) + " — " + ui.formats().date(m.date());
        }

        @Override
        public Node header() {
            DetailList d = new DetailList();
            d.add(messages.get("deposit.amount"), ui.formats().money(m.amount()));
            if (m.transactionId() != null) {
                d.add(messages.get("deposit.account"), account(m));
            }
            if (m.appliedTo() != null) {
                d.add(messages.get("deposit.appliedTo"), messages.label(m.appliedTo()));
            }
            d.add(messages.get("deposit.label"), m.label());
            d.add(messages.get("common.recordedBy"), m.userName() + " — " + ui.formats().dateTime(m.recordedAt()));
            d.add(messages.get("common.state"), state(m).text(), state(m).tone());
            d.total(messages.get("ledger.deposit.held"), ui.formats().money(
                    heldByDriver.getOrDefault(m.driverId(), Money.zero(settings.currency()))));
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
        public DepositMovement toEntity() {
            return m;
        }
    }
}
