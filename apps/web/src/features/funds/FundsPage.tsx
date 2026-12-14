import { useState } from "react";
import dayjs from "dayjs";
import { Alert, App, Button, DatePicker, Drawer, Empty, Form, Input, Modal, Result, Select, Space, Spin, Table, Tabs, Tag, Typography,
    type TableColumnsType } from "antd";
import { LockOutlined, SwapOutlined, WarningOutlined } from "@ant-design/icons";
import { Link } from "@tanstack/react-router";
import { useFundEntries, useFundsStatus, useFundGaps, useFunds, useFundTransfer } from "./api";
import type { Fund, FundEntry, FundPart, FundsOverview, GapLine, PlanLine } from "./types";
import { glLabel } from "./CoverSelect";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { MoneyInput } from "@/components/inputs";
import { PeriodPicker, thisMonth, type PeriodValue } from "@/components/finance/PeriodPicker";
import { PlanLock, useFeature } from "../settings/access";
import { useSession } from "@/lib/session";
import { errorMessage } from "@/lib/errors";
import { formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

/** Amount cells on one line (the header may still wrap). */
const nowrap = () => ({ className: "fms-nowrap" });

/** A row of the table: a fund, or the owner's fund (id null, derived: consolidated − funds). */
interface Row {
    key: string;
    fund: Fund | null;
    /** GL number (10400 for the owner's). */
    number: string;
    name: string;
    balance: number;
    owed: number;
    allocated: number;
    spent: number;
    backlog: number;
    negative: boolean;
}

function rowsOf(data: FundsOverview): Row[] {
    const rows: Row[] = data.funds.filter((f) => f.active || f.balance !== 0).map((f) => ({
        key: String(f.id), fund: f, number: f.number, name: f.name, balance: f.balance, owed: f.owed, allocated: f.allocated, spent: f.spent,
        backlog: f.backlog, negative: f.negative,
    }));
    rows.push({ key: "owner", fund: null, number: data.ownerNumber, name: t("fund.owner"), balance: data.owner, owed: 0, allocated: 0, spent: 0,
        backlog: 0, negative: data.owner < 0 });
    return rows;
}

/**
 * Finance › Envelopes (GL, ADR SaaS-009 / SaaS-010). The money stays in the real accounts; each envelope is a label on
 * the consolidated cash: owed every day (salaries, taxes, instalments, provisions), filled only by validated
 * collections (never more than received, the rest carried), used by the outflows of its categories; what no envelope
 * holds is the owner's. Standard (fund_accounting). In Basic (ADR SaaS-011 §4): locked if the organisation never
 * used them (the menu entry too), frozen and read only if it did under Standard.
 */
export function FundsPage() {
    const feature = useFeature("fund_accounting");
    const status = useFundsStatus(!feature.loading && !feature.entitled);
    if (feature.loading || (!feature.entitled && status.isPending)) {
        return <div className="fms-panel"><Spin /></div>;
    }
    if (!feature.entitled) {
        if (status.error) {
            return <div className="fms-panel"><Alert type="error" showIcon title={errorMessage(status.error)} /></div>;
        }
        if (!status.data?.history) {
            return <LockedFunds />;
        }
    }
    const frozenOn = feature.entitled ? null : status.data?.frozenOn ?? null;
    return <FundsContent frozen={!feature.entitled} frozenOn={frozenOn} />;
}

/** Basic, envelopes never used: nothing to show, what Standard brings. Also reached by the address. */
function LockedFunds() {
    const { me } = useSession();
    return (
        <div className="fms-panel">
            <Result icon={<LockOutlined />} title={<Space>{t("fund.locked.title")}<PlanLock feature="fund_accounting" /></Space>}
                    subTitle={t("fund.locked.text")}
                    extra={me?.role === "OWNER" ? (
                        <Link to="/settings" search={{ tab: "subscription" }}><Button type="primary">{t("fund.locked.upgrade")}</Button></Link>
                    ) : undefined} />
        </div>
    );
}

function FundsContent({ frozen, frozenOn }: { frozen: boolean; frozenOn: string | null }) {
    const { me } = useSession();
    // frozen: open on the month of the latest movement, the current one shows nothing moved
    const [month, setMonth] = useState((frozenOn ? dayjs(frozenOn) : dayjs()).format("YYYY-MM"));
    const funds = useFunds(month);
    const [entriesOf, setEntriesOf] = useState<Row | null>(null);
    const [transfer, setTransfer] = useState<{ from: number | null; to: number | null } | null>(null);
    const data = funds.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const owner = me?.role === "OWNER";
    const writable = owner && !!data?.enabled;

    const columns: TableColumnsType<Row> = [
        { title: t("fund.number"), dataIndex: "number", key: "number", width: 90, onCell: nowrap,
            render: (v: string) => <Typography.Text strong>{v}</Typography.Text> },
        { title: t("fund.name"), key: "name", render: (_, r) => (
                <Space size={0} orientation="vertical">
                    <Typography.Text strong>{r.name}{r.fund && !r.fund.active && <Tag style={{ marginLeft: 8 }}>{t("fund.inactive.tag")}</Tag>}</Typography.Text>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                        {r.fund === null ? t("fund.owner.caption")
                            : r.fund.kind === "PROVISION" ? `${t("enum.FundKind.PROVISION")}${r.fund.basis ? ` · ${t(`enum.AllocationBasis.${r.fund.basis}`)}` : ""}`
                                : t(`fund.caption.${r.fund.kind}`)}
                    </Typography.Text>
                </Space>
            ) },
        { title: t("fund.owed"), key: "owed", align: "right", onCell: nowrap, responsive: ["lg"],
            render: (_, r) => (r.fund ? money(r.owed) : "—") },
        { title: t("fund.allocated"), key: "allocated", align: "right", onCell: nowrap, responsive: ["md"],
            render: (_, r) => (r.fund ? <Amount value={r.allocated} currency={currency} signed /> : "—") },
        { title: t("fund.spent"), key: "spent", align: "right", onCell: nowrap, responsive: ["md"],
            render: (_, r) => (r.fund ? <Amount value={-r.spent} currency={currency} signed /> : "—") },
        { title: t("fund.balance"), key: "balance", align: "right", onCell: nowrap, render: (_, r) => (
                <Space size={4}>
                    {r.negative && <WarningOutlined style={{ color: "var(--ant-color-error)" }} />}
                    <Typography.Text strong type={r.negative ? "danger" : undefined}>{money(r.balance)}</Typography.Text>
                </Space>
            ) },
        { title: t("fund.backlog"), key: "backlog", align: "right", onCell: nowrap, responsive: ["md"],
            render: (_, r) => (r.backlog > 0 ? <Typography.Text type="warning">{money(r.backlog)}</Typography.Text> : "—") },
        { title: "", key: "actions", align: "right", responsive: ["sm"], render: (_, r) => (
                <Space size={0} onClick={(e) => e.stopPropagation()}>
                    {writable && (
                        <Button size="small" type="link" icon={<SwapOutlined />}
                                onClick={() => setTransfer(r.fund ? { from: r.fund.id, to: null } : { from: null, to: null })}>
                            {t("fund.transfer")}
                        </Button>
                    )}
                </Space>
            ) },
    ];

    const kpis = data && (
        <Kpis>
            <Kpi label={t("fund.kpi.consolidated")} value={money(data.consolidated)} caption={t("fund.kpi.consolidated.caption")} />
            <Kpi label={t("fund.kpi.reserved")} value={money(data.reserved)} caption={t("fund.kpi.reserved.caption", data.funds.length)} />
            <Kpi label={t("fund.kpi.owner")} value={money(data.owner)} tone={data.owner < 0 ? "negative" : "positive"}
                 caption={t("fund.kpi.owner.caption")} />
            <Kpi label={t("fund.kpi.backlog")} value={money(data.backlog)} tone={data.backlog > 0 ? "warning" : undefined}
                 caption={t("fund.kpi.backlog.caption")} />
        </Kpis>
    );
    const monthPicker = (
        <DatePicker picker="month" allowClear={false} value={dayjs(`${month}-01`)} format="MMMM YYYY"
                    onChange={(d) => d && setMonth(d.format("YYYY-MM"))} disabledDate={(d) => d.isAfter(dayjs(), "month")} />
    );

    const envelopes = (
        <>
            {kpis}
            <div className="fms-toolbar">
                <Space wrap>
                    {monthPicker}
                    <Typography.Text type="secondary">{t("fund.month.caption")}</Typography.Text>
                </Space>
                {writable && (
                    <Button type="primary" icon={<SwapOutlined />} onClick={() => setTransfer({ from: null, to: null })}>
                        {t("fund.transfer")}
                    </Button>
                )}
            </div>
            {funds.error ? <Alert type="error" showIcon title={errorMessage(funds.error)} /> : (
                <Table<Row> rowKey="key" size="middle" columns={columns} dataSource={data ? rowsOf(data) : []}
                            loading={funds.isPending || funds.isFetching} pagination={false}
                            rowClassName={(r) => (r.fund === null ? "fms-row-total" : "")}
                            expandable={{
                                rowExpandable: (r) => (r.fund?.parts.length ?? 0) > 0,
                                expandedRowRender: (r) => <LoanParts parts={r.fund?.parts ?? []} currency={currency} />,
                            }}
                            onRow={(r) => ({ onClick: () => r.fund && setEntriesOf(r), style: { cursor: r.fund ? "pointer" : undefined } })}
                            locale={{ emptyText: <Empty description={t("fund.empty")} /> }} />
            )}
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("fund.explain")}</Typography.Paragraph>
        </>
    );

    return (
        <div className="fms-panel">
            {frozen && (
                <Alert type="warning" showIcon style={{ marginBottom: 16 }}
                       title={<Space>{t("fund.frozen.title")}<PlanLock feature="fund_accounting" /></Space>}
                       description={frozenOn ? t("fund.frozen.text", formatDate(frozenOn)) : t("fund.frozen.textEmpty")} />
            )}
            <Tabs destroyOnHidden items={[
                { key: "envelopes", label: t("fund.tab.envelopes"), children: envelopes },
                // the month's plan is computed from today's settings: Standard only, never part of the frozen history
                ...(frozen ? [] : [{ key: "plan", label: t("fund.tab.plan"), children: (
                        <>
                            <div className="fms-toolbar"><Space wrap>{monthPicker}</Space></div>
                            {data && <PlanTable plan={data.plan} consolidated={data.consolidated} currency={currency} />}
                        </>
                    ) }]),
                { key: "gaps", label: t("fund.tab.gaps"), children: <GapsTab month={month} currency={currency} /> },
            ]} />
            <EntriesDrawer row={entriesOf} currency={currency} onClose={() => setEntriesOf(null)} />
            {data && <TransferModal open={transfer !== null} preset={transfer} data={data} onClose={() => setTransfer(null)} />}
        </div>
    );
}

function EntriesDrawer({ row, currency, onClose }: { row: Row | null; currency: string; onClose: () => void }) {
    const [period, setPeriod] = useState<PeriodValue>(thisMonth());
    const entries = useFundEntries(row?.fund?.id ?? null, period.from, period.to);
    const columns: TableColumnsType<FundEntry> = [
        { title: t("transfer.date"), dataIndex: "date", width: 110, render: (v: string) => formatDate(v) },
        { title: t("fund.entry.label"), key: "label", render: (_, e) => (
                <Space size={0} orientation="vertical">
                    <span>{e.label}</span>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                        {t(`enum.FundEntryKind.${e.kind}`)}
                        {e.basis && ` · ${t(e.basis)}`}
                        {e.kind === "TRANSFER" && ` · ${e.withOwner ? t("fund.owner") : e.peerName ?? ""}`}
                    </Typography.Text>
                </Space>
            ) },
        { title: t("fund.entry.amount"), key: "amount", align: "right", render: (_, e) => <Amount value={e.amount} currency={currency} signed /> },
    ];
    return (
        <Drawer open={row !== null} onClose={onClose} size={640} destroyOnHidden
                title={<Space>{row ? glLabel(row.number, row.name) : ""}<Typography.Text type="secondary">{row ? formatMoney(row.balance, currency) : ""}</Typography.Text></Space>}>
            <div className="fms-toolbar"><PeriodPicker value={period} onChange={setPeriod} /></div>
            {entries.error ? <Alert type="error" showIcon title={errorMessage(entries.error)} /> : (
                <Table<FundEntry> rowKey="id" size="small" columns={columns} dataSource={entries.data ?? []}
                                  loading={entries.isPending && row !== null} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                  locale={{ emptyText: <Empty description={t("fund.entries.empty")} /> }} />
            )}
        </Drawer>
    );
}

const OWNER = -1;

function TransferModal({ open, preset, data, onClose }: {
    open: boolean;
    preset: { from: number | null; to: number | null } | null;
    data: FundsOverview;
    onClose: () => void;
}) {
    const { message } = App.useApp();
    const transfer = useFundTransfer();
    const [from, setFrom] = useState<number>(OWNER);
    const [to, setTo] = useState<number | null>(null);
    const [amount, setAmount] = useState<number | null>(null);
    const [label, setLabel] = useState("");
    const [error, setError] = useState<string | null>(null);
    const [seen, setSeen] = useState<typeof preset>(null);
    if (open && preset !== seen) {
        setSeen(preset);
        setFrom(preset?.from ?? OWNER);
        setTo(preset?.to ?? null);
        setAmount(null);
        setLabel("");
        setError(null);
    }
    const owner = { value: OWNER, label: `${glLabel(data.ownerNumber, t("fund.owner"))} · ${formatMoney(data.owner, data.currency)}` };
    const option = (f: Fund) => ({ value: f.id, label: `${glLabel(f.number, f.name)} · ${formatMoney(f.balance, data.currency)}` });
    // to: an active GL; from: also a GL switched off that still holds money (e.g. Emprunts when the loans are no longer
    // funded by the collections)
    const options = [owner, ...data.funds.filter((f) => f.active).map(option)];
    const fromOptions = [owner, ...data.funds.filter((f) => f.active || f.balance !== 0).map(option)];
    const id = (v: number | null) => (v === OWNER ? null : v);

    const submit = async () => {
        setError(null);
        try {
            await transfer.mutateAsync({ fromFundId: id(from), toFundId: id(to ?? OWNER), amount, label: label.trim() || null });
            void message.success(t("fund.transfer.done"));
            onClose();
        } catch (e) {
            setError(errorMessage(e));
        }
    };

    return (
        <Modal open={open} title={t("fund.transfer.title")} onCancel={onClose} onOk={() => void submit()}
               okText={t("fund.transfer")} confirmLoading={transfer.isPending} destroyOnHidden
               okButtonProps={{ disabled: to === null || amount === null || amount <= 0 || to === from }}>
            <Typography.Paragraph type="secondary">{t("fund.transfer.text")}</Typography.Paragraph>
            {error && <Alert type="error" showIcon style={{ marginBottom: 12 }} title={error} />}
            <Form layout="vertical">
                <Form.Item label={t("fund.transfer.from")}>
                    <Select value={from} onChange={setFrom} options={fromOptions} />
                </Form.Item>
                <Form.Item label={t("fund.transfer.to")}>
                    <Select value={to ?? undefined} onChange={setTo} options={options.filter((o) => o.value !== from)}
                            placeholder={t("fund.transfer.to.prompt")} />
                </Form.Item>
                <Form.Item label={t("fund.transfer.amount")}>
                    <MoneyInput id="amount" value={amount} onChange={setAmount} />
                </Form.Item>
                <Form.Item label={t("fund.transfer.label")}>
                    <Input value={label} onChange={(e) => setLabel(e.target.value)} maxLength={200} placeholder={t("fund.transfer.label.prompt")} />
                </Form.Item>
            </Form>
        </Modal>
    );
}

/** The loans of the Emprunts GL (ADR SaaS-012): each keeps its own figures inside the single GL. */
function LoanParts({ parts, currency }: { parts: FundPart[]; currency: string }) {
    const money = (v: number) => formatMoney(v, currency);
    return (
        <Table<FundPart> rowKey="loanId" size="small" pagination={false} dataSource={parts}
                         columns={[
                             { title: t("fund.day.loan"), dataIndex: "label" },
                             { title: t("fund.owed"), key: "owed", align: "right", onCell: nowrap, render: (_, p) => money(p.owed) },
                             { title: t("fund.allocated"), key: "allocated", align: "right", onCell: nowrap,
                                 render: (_, p) => <Amount value={p.allocated} currency={currency} signed /> },
                             { title: t("fund.spent"), key: "spent", align: "right", onCell: nowrap,
                                 render: (_, p) => <Amount value={-p.spent} currency={currency} signed /> },
                             { title: t("fund.balance"), key: "balance", align: "right", onCell: nowrap,
                                 render: (_, p) => <Typography.Text strong type={p.balance < 0 ? "danger" : undefined}>{money(p.balance)}</Typography.Text> },
                             { title: t("fund.backlog"), key: "backlog", align: "right", onCell: nowrap,
                                 render: (_, p) => (p.backlog > 0 ? <Typography.Text type="warning">{money(p.backlog)}</Typography.Text> : "—") },
                         ]} />
    );
}

/** What each envelope should receive over the month (Basic's only view; Standard's "planned" tab). */
function PlanTable({ plan, consolidated, currency }: { plan: PlanLine[]; consolidated: number; currency: string }) {
    const money = (v: number) => formatMoney(v, currency);
    const total = plan.reduce((sum, l) => sum + l.amount, 0);
    return (
        <>
            <Kpis>
                <Kpi label={t("fund.plan.total")} value={money(total)} caption={t("fund.plan.total.caption")} />
                <Kpi label={t("fund.kpi.consolidated")} value={money(consolidated)} caption={t("fund.kpi.consolidated.caption")} />
                <Kpi label={t("fund.plan.left")} value={money(consolidated - total)} tone={consolidated - total < 0 ? "negative" : "positive"}
                     caption={t("fund.plan.left.caption")} />
            </Kpis>
            <Table<PlanLine> rowKey={(l) => `${l.kind}-${l.name}`} size="middle" pagination={false} dataSource={plan}
                             columns={[
                                 { title: t("fund.name"), key: "name", render: (_, l) => (
                                         <Space size={0} orientation="vertical">
                                             <Typography.Text strong>{l.name}</Typography.Text>
                                             <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t(l.basis)}</Typography.Text>
                                         </Space>
                                     ) },
                                 { title: t("fund.plan.amount"), key: "amount", align: "right", onCell: nowrap, render: (_, l) => money(l.amount) },
                             ]}
                             summary={() => (
                                 <Table.Summary.Row className="fms-row-total">
                                     <Table.Summary.Cell index={0}>{t("fund.plan.total")}</Table.Summary.Cell>
                                     <Table.Summary.Cell index={1} align="right">{money(total)}</Table.Summary.Cell>
                                 </Table.Summary.Row>
                             )} />
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("fund.plan.explain")}</Typography.Paragraph>
        </>
    );
}

/** Gaps register: what an envelope was owed for a payslip against the payslip (information only). */
function GapsTab({ month, currency }: { month: string; currency: string }) {
    const from = dayjs(`${month}-01`).subtract(11, "month").format("YYYY-MM");
    const gaps = useFundGaps(from, month);
    const money = (v: number) => formatMoney(v, currency);
    return (
        <>
            <Typography.Paragraph type="secondary">{t("fund.gaps.intro")}</Typography.Paragraph>
            {gaps.error ? <Alert type="error" showIcon title={errorMessage(gaps.error)} /> : (
                <Table<GapLine> rowKey="id" size="middle" loading={gaps.isPending} dataSource={gaps.data ?? []}
                    pagination={{ pageSize: 20, hideOnSinglePage: true }} scroll={{ x: 760 }}
                    locale={{ emptyText: <Empty description={t("fund.gaps.empty")} /> }}
                    rowClassName={(g) => (g.cancelled ? "fms-row-muted" : "")}
                    columns={[
                        { title: t("fund.gaps.period"), dataIndex: "period", width: 100, render: (p: string) => dayjs(`${p}-01`).format("MMM YYYY") },
                        { title: t("payroll.payee"), dataIndex: "payeeName" },
                        { title: t("fund.name"), dataIndex: "fundName" },
                        { title: t("fund.gaps.estimated"), key: "estimated", align: "right", onCell: nowrap, render: (_, g) => money(g.estimated) },
                        { title: t("fund.gaps.actual"), key: "actual", align: "right", onCell: nowrap, render: (_, g) => money(g.actual) },
                        { title: t("fund.gaps.gap"), key: "gap", align: "right", onCell: nowrap, render: (_, g) => (
                                <Space size={4}>
                                    {g.gap === 0 ? money(0) : `${g.gap > 0 ? "+" : "−"}${money(Math.abs(g.gap))}`}
                                    {g.gap !== 0 && !g.cancelled && <Tag>{t(g.gap > 0 ? "fund.gaps.owedAgain" : "fund.gaps.released")}</Tag>}
                                    {g.cancelled && <Tag>{t("fund.gaps.cancelled")}</Tag>}
                                </Space>
                            ) },
                        { title: t("fund.gaps.withheld"), key: "withheld", align: "right", onCell: nowrap, responsive: ["lg"],
                            render: (_, g) => (g.withheld !== 0 ? money(g.withheld) : "—") },
                    ]} />
            )}
        </>
    );
}
