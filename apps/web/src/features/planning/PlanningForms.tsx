import {type ReactNode, useState} from "react";
import { Alert, Button, Card, Col, Form, Input, Row, Segmented, Select, Space, Table, Tag, Typography,
    type TableColumnsType } from "antd";
import { DeleteOutlined, PlusOutlined } from "@ant-design/icons";
import { useFieldArray, useForm, type FieldValues, type Path, type UseFormSetError } from "react-hook-form";
import { useExpansion, useFinancing, useVehicleEconomics } from "./api";
import { SCENARIOS, type ExpansionRow, type ExpansionVehicle, type ExpansionView, type FinancingOffer,
    type FinancingResult, type FinancingView, type Scenario } from "./types";
import { monthLabel } from "./format.ts";
import { ChartSlot, Intro, ScenarioLines, ScenarioName } from "./shared";
import { Field } from "@/components/Field";
import { IntegerInput, MoneyInput, PercentInput } from "@/components/inputs";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { ApiError } from "@/lib/api";
import { errorMessage } from "@/lib/errors";
import { formatBp, formatMoney } from "@/lib/format";
import { useSession } from "@/lib/session";
import { useFeature } from "../settings/access";
import { t } from "@/i18n/t";

const nowrap = () => ({ className: "fms-nowrap" });

/** Server field errors ("vehicles[0].price") under their fields ("vehicles.0.price"); the others returned. */
function serverErrors<T extends FieldValues>(error: unknown, setError: UseFormSetError<T>, known: (path: string) => boolean): string[] {
    if (error instanceof ApiError && error.code === "validation_failed") {
        const global: string[] = [];
        for (const fe of error.fieldErrors) {
            const path = fe.field.replace(/\[(\d+)]/g, ".$1");
            const text = t(fe.messageKey, ...fe.args);
            if (known(path)) {
                setError(path as Path<T>, { type: "server", message: text });
            } else {
                global.push(text);
            }
        }
        return global;
    }
    return [errorMessage(error)];
}

function useMoney() {
    const { me } = useSession();
    const currency = me?.organisation.currency ?? "XAF";
    return { currency, money: (v: number | null | undefined) => (v === null || v === undefined ? "—" : formatMoney(v, currency)) };
}

// ---------------------------------------------------------------------------------------------- expansion

const VEHICLE_FIELDS = ["label", "count", "price", "downPayment", "annualRate", "loanMonths", "fees", "monthlyInsurance",
    "dailyCollection", "daysPerMonth", "commission", "fixedSalary", "monthlyCosts"];

const newVehicle = (): ExpansionVehicle => ({
    label: t("planning.x.defaultLabel"), count: 1, price: null, downPayment: null, annualRate: null, loanMonths: 36,
    fees: 0, monthlyInsurance: 0, dailyCollection: null, daysPerMonth: 24, commission: 0, fixedSalary: 0, monthlyCosts: null,
});

interface ExpansionValues {
    horizon: number;
    vehicles: ExpansionVehicle[];
}

/** New vehicles bought next month: what they cost, what they bring, when the money put in comes back. */
export function ExpansionTab() {
    const { money } = useMoney();
    const form = useForm<ExpansionValues>({ defaultValues: { horizon: 36, vehicles: [newVehicle()] } });
    const list = useFieldArray({ control: form.control, name: "vehicles" });
    const run = useExpansion();
    const [errors, setErrors] = useState<string[]>([]);
    const [scenario, setScenario] = useState<Scenario>("BASE");
    const c = form.control;

    const submit = form.handleSubmit(async (values) => {
        setErrors([]);
        form.clearErrors();
        try {
            await run.mutateAsync(values);
        } catch (error) {
            setErrors(
                serverErrors(
                    error,
                    form.setError,
                    (p) =>
                        p === "horizon" ||
                        (/^vehicles\.\d+\.(\w+)$/.test(p) &&
                            (VEHICLE_FIELDS as readonly string[]).includes(p.split(".")[2] ?? ""))
                )
            );
        }
    });

    return (
        <>
            <Intro>{t("planning.expansion.intro")}</Intro>
            <Form layout="vertical" component="div">
                {list.fields.map((item, i) => (
                    <Card key={item.id} size="small" className="fms-planning-card"
                          title={<Field control={c} name={`vehicles.${i}.label`}>
                              {(f) => <Input {...f} variant="borderless" maxLength={40} aria-label={t("planning.x.label")} style={{ fontWeight: 600, paddingInline: 0 }} />}
                          </Field>}
                          extra={list.fields.length > 1 && (
                              <Button type="text" danger icon={<DeleteOutlined />} aria-label={t("common.delete")} onClick={() => list.remove(i)} />
                          )}>
                        <Row gutter={24}>
                            <Col xs={24} lg={8}>
                                <Typography.Text type="secondary" className="fms-planning-group">{t("planning.x.group.purchase")}</Typography.Text>
                                <Field control={c} name={`vehicles.${i}.count`} label={t("planning.x.count")}>
                                    {(f) => <IntegerInput id={f.name} value={f.value} onChange={f.onChange} min={1} max={50} />}
                                </Field>
                                <Field control={c} name={`vehicles.${i}.price`} label={t("planning.x.price")} required>
                                    {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                                <Field control={c} name={`vehicles.${i}.downPayment`} label={t("planning.x.downPayment")}
                                       help={t("planning.x.downPayment.help")}>
                                    {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                            </Col>
                            <Col xs={24} lg={8}>
                                <Typography.Text type="secondary" className="fms-planning-group">{t("planning.x.group.loan")}</Typography.Text>
                                <Field control={c} name={`vehicles.${i}.annualRate`} label={t("planning.x.rate")}>
                                    {(f) => <PercentInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                                <Field control={c} name={`vehicles.${i}.loanMonths`} label={t("planning.x.loanMonths")}>
                                    {(f) => <IntegerInput id={f.name} value={f.value} onChange={f.onChange} min={1} max={120} unit={t("planning.unit.months")} />}
                                </Field>
                                <Row gutter={12}>
                                    <Col span={12}>
                                        <Field control={c} name={`vehicles.${i}.fees`} label={t("planning.x.fees")}>
                                            {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                        </Field>
                                    </Col>
                                    <Col span={12}>
                                        <Field control={c} name={`vehicles.${i}.monthlyInsurance`} label={t("planning.x.insurance")}>
                                            {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                        </Field>
                                    </Col>
                                </Row>
                            </Col>
                            <Col xs={24} lg={8}>
                                <Typography.Text type="secondary" className="fms-planning-group">{t("planning.x.group.operations")}</Typography.Text>
                                <Row gutter={12}>
                                    <Col span={14}>
                                        <Field control={c} name={`vehicles.${i}.dailyCollection`} label={t("planning.x.daily")} required>
                                            {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                        </Field>
                                    </Col>
                                    <Col span={10}>
                                        <Field control={c} name={`vehicles.${i}.daysPerMonth`} label={t("planning.x.days")} required>
                                            {(f) => <IntegerInput id={f.name} value={f.value} onChange={f.onChange} max={31} />}
                                        </Field>
                                    </Col>
                                </Row>
                                <Row gutter={12}>
                                    <Col span={10}>
                                        <Field control={c} name={`vehicles.${i}.commission`} label={t("planning.x.commission")}>
                                            {(f) => <PercentInput id={f.name} value={f.value} onChange={f.onChange} />}
                                        </Field>
                                    </Col>
                                    <Col span={14}>
                                        <Field control={c} name={`vehicles.${i}.fixedSalary`} label={t("planning.x.salary")}>
                                            {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                        </Field>
                                    </Col>
                                </Row>
                                <Field control={c} name={`vehicles.${i}.monthlyCosts`} label={t("planning.x.costs")} required
                                       help={t("planning.x.costs.help")}>
                                    {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                            </Col>
                        </Row>
                    </Card>
                ))}
                <div className="fms-toolbar">
                    <Button icon={<PlusOutlined />} disabled={list.fields.length >= 10} onClick={() => list.append(newVehicle())}>
                        {t("planning.x.add")}
                    </Button>
                    <Space>
                        <Field control={c} name="horizon">
                            {(f) => <Select id="horizon" value={f.value} onChange={f.onChange} style={{ width: 160 }}
                                            options={[12, 24, 36, 48, 60].map((h) => ({ value: h, label: t("planning.horizon.months", h) }))} />}
                        </Field>
                        <Button type="primary" loading={run.isPending} onClick={() => void submit()}>{t("planning.x.run")}</Button>
                    </Space>
                </div>
            </Form>
            {errors.map((e) => <Alert key={e} type="error" showIcon title={e} style={{ marginBottom: 12 }} />)}
            {run.data && <ExpansionResults view={run.data} scenario={scenario} onScenario={setScenario} money={money} />}
        </>
    );
}

function ExpansionResults({ view, scenario, onScenario, money }: {
    view: ExpansionView;
    scenario: Scenario;
    onScenario: (s: Scenario) => void;
    money: (v: number | null) => string;
}) {
    const of = (s: Scenario) => view.scenarios.find((r) => r.scenario === s)!;
    const shown = of(scenario);
    const base = of("BASE");
    const paybackLabel = (m: number | null) => (m === null ? t("planning.x.noPayback", view.horizon)
        : t("planning.x.paybackIn", m, monthLabel(base.rows[m - 1]?.month ?? "")));
    const columns: TableColumnsType<ExpansionRow> = [
        { title: t("planning.month"), dataIndex: "month", onCell: nowrap, render: (m: string) => <Typography.Text strong>{monthLabel(m)}</Typography.Text> },
        { title: t("planning.collections"), dataIndex: "collections", align: "right", onCell: nowrap, render: money },
        { title: t("planning.x.driver"), dataIndex: "driver", align: "right", onCell: nowrap, render: (v: number) => money(-v) },
        { title: t("planning.x.costsCol"), dataIndex: "costs", align: "right", onCell: nowrap, render: (v: number) => money(-v) },
        { title: t("planning.loans"), dataIndex: "instalments", align: "right", onCell: nowrap, render: (v: number) => money(-v) },
        { title: t("planning.x.purchase"), dataIndex: "purchase", align: "right", onCell: nowrap,
            render: (v: number) => (v === 0 ? "—" : money(-v)) },
        { title: t("planning.x.net"), dataIndex: "net", align: "right", onCell: nowrap, render: (v: number) => (
                <Typography.Text type={v < 0 ? "danger" : "success"}>{money(v)}</Typography.Text>) },
        { title: t("planning.x.cumulative"), dataIndex: "cumulative", align: "right", onCell: nowrap, render: (v: number) => (
                <Typography.Text strong type={v < 0 ? undefined : "success"}>{money(v)}</Typography.Text>) },
        { title: t("planning.x.closing"), dataIndex: "closing", align: "right", onCell: nowrap, render: (v: number | null) => (
                v === null ? <Typography.Text type="secondary">—</Typography.Text>
                    : <Typography.Text type={v < 0 ? "danger" : undefined}>{money(v)}</Typography.Text>) },
    ];
    return (
        <div style={{ marginTop: 20 }}>
            {SCENARIOS.map((s) => of(s)).filter((r) => r.firstNegative).slice(0, 1).map((r) => (
                <Alert key={r.scenario} type={r.scenario === "PRUDENT" ? "warning" : "error"} showIcon style={{ marginBottom: 12 }}
                       title={t("planning.x.short", t(`planning.scenario.${r.scenario}`), monthLabel(r.firstNegative!), money(r.minimum))} />
            ))}
            <Kpis>
                <Kpi label={t("planning.x.investment")} value={money(base.investment)} caption={t("planning.x.investment.caption")} />
                <Kpi label={t("planning.x.monthlyNet")} value={money(base.monthlyNet)} tone={base.monthlyNet < 0 ? "negative" : "positive"}
                     caption={t("planning.x.monthlyNet.caption")} />
                <Kpi label={t("planning.x.payback")} value={base.paybackMonth === null ? "—" : t("planning.unit.monthsN", base.paybackMonth)}
                     tone={base.paybackMonth === null ? "negative" : undefined} caption={paybackLabel(base.paybackMonth)} />
                <Kpi label={t("planning.x.lowest")} value={money(base.minimum)} tone={base.minimum !== null && base.minimum < 0 ? "negative" : undefined}
                     caption={t("planning.x.lowest.caption", view.fleetMonths)} />
            </Kpis>
            <Space size={[8, 8]} wrap style={{ marginBottom: 12 }}>
                {SCENARIOS.map((s) => (
                    <Tag key={s} className="fms-planning-tag"><ScenarioName scenario={s} /> · {of(s).paybackMonth === null
                        ? t("planning.x.noPaybackShort") : t("planning.x.paybackShort", of(s).paybackMonth!)}</Tag>
                ))}
            </Space>
            <Typography.Title level={5}>{t("planning.x.chart")}</Typography.Title>
            <ChartSlot>
                <ScenarioLines months={base.rows.map((r) => r.month)} format={(v) => money(v)}
                               series={Object.fromEntries(view.scenarios.map((s) => [s.scenario, s.rows.map((r) => r.cumulative)]))} />
            </ChartSlot>
            <div className="fms-toolbar" style={{ marginTop: 16 }}>
                <Segmented value={scenario} onChange={(v) => onScenario(v as Scenario)}
                           options={SCENARIOS.map((s) => ({ value: s, label: <ScenarioName scenario={s} /> }))} />
            </div>
            <Table<ExpansionRow> rowKey="index" size="small" columns={columns} dataSource={shown.rows} pagination={{ pageSize: 12 }}
                                 scroll={{ x: 1100 }} />
        </div>
    );
}

// ---------------------------------------------------------------------------------------------- financing

const OFFER_FIELDS = ["label", "amount", "annualRate", "months", "fees", "monthlyInsurance"];

const newOffer = (n: number, amount: number | null = null): FinancingOffer => ({
    label: t("planning.f.defaultLabel", n), amount, annualRate: null, months: 36, fees: 0, monthlyInsurance: 0,
});

interface FinancingValues {
    offers: FinancingOffer[];
    contribution: number | null;
}

/** Financing offers side by side: payment, total cost, effective rate, and whether the vehicle can carry it. */
export function FinancingTab() {
    const { money } = useMoney();
    const economics = useFeature("vehicle_economics");
    const vehicles = useVehicleEconomics(economics.entitled);
    const form = useForm<FinancingValues>({ defaultValues: { offers: [newOffer(1), newOffer(2)], contribution: null } });
    const list = useFieldArray({ control: form.control, name: "offers" });
    const run = useFinancing();
    const [errors, setErrors] = useState<string[]>([]);
    const c = form.control;

    const submit = form.handleSubmit(async (values) => {
        setErrors([]);
        form.clearErrors();
        try {
            await run.mutateAsync(values);
        } catch (error) {
            setErrors(serverErrors(error, form.setError,
                (p) => p === "contribution" || /^offers\.\d+\.(\w+)$/.test(p) && OFFER_FIELDS.includes(p.split(".")[2] ?? "")));
        }
    });

    return (
        <>
            <Intro>{t("planning.financing.intro")}</Intro>
            <Form layout="vertical" component="div">
                <Row gutter={[16, 16]}>
                    {list.fields.map((item, i) => (
                        <Col key={item.id} xs={24} md={12} xl={6}>
                            <Card size="small" className="fms-planning-card"
                                  title={<Field control={c} name={`offers.${i}.label`}>
                                      {(f) => <Input {...f} variant="borderless" maxLength={40} aria-label={t("planning.f.label")} style={{ fontWeight: 600, paddingInline: 0 }} />}
                                  </Field>}
                                  extra={list.fields.length > 1 && (
                                      <Button type="text" danger icon={<DeleteOutlined />} aria-label={t("common.delete")} onClick={() => list.remove(i)} />
                                  )}>
                                <Field control={c} name={`offers.${i}.amount`} label={t("planning.f.amount")} required>
                                    {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                                <Row gutter={12}>
                                    <Col span={12}>
                                        <Field control={c} name={`offers.${i}.annualRate`} label={t("planning.x.rate")} required>
                                            {(f) => <PercentInput id={f.name} value={f.value} onChange={f.onChange} />}
                                        </Field>
                                    </Col>
                                    <Col span={12}>
                                        <Field control={c} name={`offers.${i}.months`} label={t("planning.f.months")} required>
                                            {(f) => <IntegerInput id={f.name} value={f.value} onChange={f.onChange} min={1} max={120} />}
                                        </Field>
                                    </Col>
                                </Row>
                                <Field control={c} name={`offers.${i}.fees`} label={t("planning.f.fees")} help={t("planning.f.fees.help")}>
                                    {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                                <Field control={c} name={`offers.${i}.monthlyInsurance`} label={t("planning.x.insurance")}>
                                    {(f) => <MoneyInput id={f.name} value={f.value} onChange={f.onChange} />}
                                </Field>
                            </Card>
                        </Col>
                    ))}
                    {list.fields.length < 4 && (
                        <Col xs={24} md={12} xl={6}>
                            <Button type="dashed" block icon={<PlusOutlined />} className="fms-planning-add"
                                    onClick={() => list.append(newOffer(list.fields.length + 1, form.getValues("offers.0.amount")))}>
                                {t("planning.f.add")}
                            </Button>
                        </Col>
                    )}
                </Row>
                <div className="fms-toolbar fms-planning-run">
                    <Space wrap align="start" size={16}>
                        <Field control={c} name="contribution" label={t("planning.f.contribution")} help={t("planning.f.contribution.help")}>
                            {(f) => <MoneyInput id="contribution" value={f.value} onChange={f.onChange} />}
                        </Field>
                        {economics.entitled && (vehicles.data?.rows.length ?? 0) > 0 && (
                            <Form.Item label={t("planning.f.fromVehicle")}>
                                <Select style={{ width: 240 }} placeholder={t("planning.f.fromVehicle.placeholder")} allowClear
                                        options={vehicles.data!.rows.map((r) => ({ value: r.vehicleId,
                                            label: `${r.registration} · ${money(r.monthlyContribution)}` }))}
                                        onChange={(id?: number) => {
                                            const row = vehicles.data!.rows.find((r) => r.vehicleId === id);
                                            form.setValue("contribution", row ? Math.max(0, row.monthlyContribution) : null);
                                        }} />
                            </Form.Item>
                        )}
                    </Space>
                    <Form.Item label=" ">
                        <Button type="primary" loading={run.isPending} onClick={() => void submit()}>{t("planning.f.run")}</Button>
                    </Form.Item>
                </div>
            </Form>
            {errors.map((e) => <Alert key={e} type="error" showIcon title={e} style={{ marginBottom: 12 }} />)}
            {run.data && <FinancingResults view={run.data} money={money} />}
        </>
    );
}

function FinancingResults({ view, money }: { view: FinancingView; money: (v: number | null) => string }) {
    const rate = (v: number) => `${new Intl.NumberFormat("fr-FR", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(v)} %`;
    type Line = { key: string; label: string; value: (o: FinancingResult) => ReactNode; strong?: boolean };
    const lines: Line[] = [
        { key: "payment", label: t("planning.f.payment"), value: (o) => money(o.monthlyPayment), strong: true },
        { key: "received", label: t("planning.f.received"), value: (o) => money(o.received) },
        { key: "interest", label: t("planning.f.interest"), value: (o) => money(o.totalInterest) },
        { key: "insurance", label: t("planning.f.insurance"), value: (o) => money(o.totalInsurance) },
        { key: "fees", label: t("planning.f.feesLine"), value: (o) => money(o.fees) },
        { key: "cost", label: t("planning.f.cost"), value: (o) => money(o.costOfCredit), strong: true },
        { key: "paid", label: t("planning.f.totalPaid"), value: (o) => money(o.totalPaid) },
        { key: "nominal", label: t("planning.f.nominal"), value: (o) => rate(o.annualRate) },
        { key: "effective", label: t("planning.f.effective"), value: (o) => rate(o.effectiveAnnualRate), strong: true },
        ...(view.contribution === null ? [] : [
            { key: "coverage", label: t("planning.f.coverage"), value: (o: FinancingResult) => (
                    <Typography.Text type={o.coverageBp !== null && o.coverageBp < 10_000 ? "danger" : "success"}>
                        {formatBp(o.coverageBp, 0)}
                    </Typography.Text>) },
            { key: "margin", label: t("planning.f.margin"), value: (o: FinancingResult) => (
                    <Typography.Text type={o.monthlyMargin !== null && o.monthlyMargin < 0 ? "danger" : undefined}>
                        {money(o.monthlyMargin)}
                    </Typography.Text>) },
        ]),
    ];
    const columns: TableColumnsType<Line> = [
        { title: "", dataIndex: "label", fixed: "left", width: 220,
            render: (v: string, l) => (l.strong ? <Typography.Text strong>{v}</Typography.Text> : v) },
        ...view.offers.map((o, i) => ({
            title: (
                <Space orientation="vertical" size={2}>
                    <span>{o.label}</span>
                    <Space size={4} wrap>
                        {o.label === view.cheapest && <Tag color="green">{t("planning.f.cheapest")}</Tag>}
                        {o.label === view.lowestRate && <Tag color="blue">{t("planning.f.lowestRate")}</Tag>}
                    </Space>
                </Space>
            ),
            key: `o${i}`, align: "right" as const, onCell: nowrap,
            render: (_: unknown, l: Line) => (l.strong ? <Typography.Text strong>{l.value(o)}</Typography.Text> : l.value(o)),
        })),
    ];
    return (
        <div style={{ marginTop: 20 }}>
            <Table<Line> rowKey="key" size="middle" columns={columns} dataSource={lines} pagination={false} scroll={{ x: 640 }} />
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("planning.financing.method")}</Typography.Paragraph>
        </div>
    );
}
