import { useState } from "react";
import dayjs from "dayjs";
import { Alert, App, Button, DatePicker, Drawer, Empty, Form, Input, Modal, Select, Space, Table, Tag, Typography,
    type TableColumnsType } from "antd";
import { SwapOutlined, WarningOutlined } from "@ant-design/icons";
import { useFundCategories, useFundEntries, useFunds, useFundTransfer } from "./api.ts";
import type { Fund, FundEntry, FundsOverview } from "./types";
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
    name: string;
    balance: number;
    allocated: number;
    spent: number;
    transferred: number;
    negative: boolean;
}

function rowsOf(data: FundsOverview): Row[] {
    const rows: Row[] = data.funds.filter((f) => f.active || f.balance !== 0).map((f) => ({
        key: String(f.id), fund: f, name: f.name, balance: f.balance, allocated: f.allocated, spent: f.spent,
        transferred: f.transferred, negative: f.negative,
    }));
    const transferred = data.funds.reduce((s, f) => s + f.transferred, 0);
    rows.push({ key: "owner", fund: null, name: t("fund.owner"), balance: data.owner, allocated: 0, spent: 0,
        transferred: -transferred, negative: data.owner < 0 });
    return rows;
}

/**
 * Finance › Funds (GL, ADR SaaS-009). The money stays in the real accounts; each fund is an envelope on the
 * consolidated cash: filled at the validation of the daily points (the provision rules, the salaries, the loans),
 * used by the outflows of its categories, and what no fund holds is the owner's. Standard (fund_accounting).
 */
export function FundsPage() {
    const { me } = useSession();
    const feature = useFeature("fund_accounting");
    const [month, setMonth] = useState(dayjs().format("YYYY-MM"));
    const funds = useFunds(month);
    const [entriesOf, setEntriesOf] = useState<Row | null>(null);
    const [transfer, setTransfer] = useState<{ from: number | null; to: number | null } | null>(null);
    const [categoriesOf, setCategoriesOf] = useState<Fund | null>(null);
    const data = funds.data;
    const currency = data?.currency ?? "XAF";
    const money = (v: number) => formatMoney(v, currency);
    const owner = me?.role === "OWNER";
    const writable = owner && !!data?.enabled;

    const columns: TableColumnsType<Row> = [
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
        { title: t("fund.allocated"), key: "allocated", align: "right", onCell: nowrap, responsive: ["md"],
            render: (_, r) => (r.fund ? <Amount value={r.allocated} currency={currency} signed /> : "—") },
        { title: t("fund.spent"), key: "spent", align: "right", onCell: nowrap, responsive: ["md"],
            render: (_, r) => (r.fund ? <Amount value={-r.spent} currency={currency} signed /> : "—") },
        { title: t("fund.transferred"), key: "transferred", align: "right", onCell: nowrap, responsive: ["lg"],
            render: (_, r) => <Amount value={r.transferred} currency={currency} signed /> },
        { title: t("fund.balance"), key: "balance", align: "right", onCell: nowrap, render: (_, r) => (
                <Space size={4}>
                    {r.negative && <WarningOutlined style={{ color: "var(--ant-color-error)" }} />}
                    <Typography.Text strong type={r.negative ? "danger" : undefined}>{money(r.balance)}</Typography.Text>
                </Space>
            ) },
        { title: "", key: "actions", align: "right", responsive: ["sm"], render: (_, r) => (
                <Space size={0} onClick={(e) => e.stopPropagation()}>
                    {writable && (
                        <Button size="small" type="link" icon={<SwapOutlined />}
                                onClick={() => setTransfer(r.fund ? { from: r.fund.id, to: null } : { from: null, to: null })}>
                            {t("fund.transfer")}
                        </Button>
                    )}
                    {writable && r.fund && r.fund.kind !== "LOAN" && (
                        <Button size="small" type="link" onClick={() => setCategoriesOf(r.fund)}>{t("fund.categories")}</Button>
                    )}
                </Space>
            ) },
    ];

    return (
        <div className="fms-panel">
            {!feature.loading && !feature.entitled && (
                <Alert type="info" showIcon style={{ marginBottom: 16 }}
                       title={<Space>{t("fund.locked.title")}<PlanLock feature="fund_accounting" /></Space>}
                       description={t("fund.locked.text")} />
            )}
            {data && (
                <Kpis>
                    <Kpi label={t("fund.kpi.consolidated")} value={money(data.consolidated)} caption={t("fund.kpi.consolidated.caption")} />
                    <Kpi label={t("fund.kpi.reserved")} value={money(data.reserved)} caption={t("fund.kpi.reserved.caption", data.funds.length)} />
                    <Kpi label={t("fund.kpi.owner")} value={money(data.owner)} tone={data.owner < 0 ? "negative" : "positive"}
                         caption={t("fund.kpi.owner.caption")} />
                    <Kpi label={t("fund.kpi.negative")} value={data.funds.filter((f) => f.negative).length}
                         tone={data.funds.some((f) => f.negative) ? "warning" : undefined} caption={t("fund.kpi.negative.caption")} />
                </Kpis>
            )}
            <div className="fms-toolbar">
                <Space wrap>
                    <DatePicker picker="month" allowClear={false} value={dayjs(`${month}-01`)} format="MMMM YYYY"
                                onChange={(d) => d && setMonth(d.format("YYYY-MM"))} disabledDate={(d) => d.isAfter(dayjs(), "month")} />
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
                            onRow={(r) => ({ onClick: () => r.fund && setEntriesOf(r), style: { cursor: r.fund ? "pointer" : undefined } })}
                            locale={{ emptyText: <Empty description={t("fund.empty")} /> }} />
            )}
            <Typography.Paragraph type="secondary" style={{ marginTop: 12 }}>{t("fund.explain")}</Typography.Paragraph>
            <EntriesDrawer row={entriesOf} currency={currency} onClose={() => setEntriesOf(null)} />
            {data && <TransferModal open={transfer !== null} preset={transfer} data={data} onClose={() => setTransfer(null)} />}
            {data && <CategoriesModal fund={categoriesOf} data={data} onClose={() => setCategoriesOf(null)} />}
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
                title={<Space>{row?.name}<Typography.Text type="secondary">{row ? formatMoney(row.balance, currency) : ""}</Typography.Text></Space>}>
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
    const options = [
        { value: OWNER, label: `${t("fund.owner")} · ${formatMoney(data.owner, data.currency)}` },
        ...data.funds.filter((f) => f.active).map((f) => ({ value: f.id, label: `${f.name} · ${formatMoney(f.balance, data.currency)}` })),
    ];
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
                    <Select value={from} onChange={setFrom} options={options} />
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

function CategoriesModal({ fund, data, onClose }: { fund: Fund | null; data: FundsOverview; onClose: () => void }) {
    const { message } = App.useApp();
    const save = useFundCategories();
    const [ids, setIds] = useState<number[]>([]);
    const [seen, setSeen] = useState<Fund | null>(null);
    const [error, setError] = useState<string | null>(null);
    if (fund && fund !== seen) {
        setSeen(fund);
        setIds(fund.categoryIds);
        setError(null);
    }
    const taken = new Map(data.categories.filter((c) => c.fundId !== null && c.fundId !== fund?.id)
        .map((c) => [c.id, data.funds.find((f) => f.id === c.fundId)?.name ?? ""]));

    const submit = async () => {
        if (!fund) return;
        setError(null);
        try {
            await save.mutateAsync({ fundId: fund.id, categoryIds: ids });
            void message.success(t("fund.categories.saved", fund.name));
            onClose();
        } catch (e) {
            setError(errorMessage(e));
        }
    };

    return (
        <Modal open={fund !== null} title={t("fund.categories.title", fund?.name ?? "")} onCancel={onClose}
               onOk={() => void submit()} okText={t("common.save")} confirmLoading={save.isPending} destroyOnHidden>
            <Typography.Paragraph type="secondary">{t("fund.categories.text")}</Typography.Paragraph>
            {error && <Alert type="error" showIcon style={{ marginBottom: 12 }} title={error} />}
            <Select mode="multiple" style={{ width: "100%" }} value={ids} onChange={setIds} optionFilterProp="label"
                    options={data.categories.map((c) => ({
                        value: c.id,
                        label: taken.has(c.id) ? `${c.name} (${taken.get(c.id)})` : c.name,
                    }))} />
            <Typography.Paragraph type="secondary" style={{ marginTop: 8, marginBottom: 0 }}>{t("fund.categories.move")}</Typography.Paragraph>
        </Modal>
    );
}
