import { useEffect, useState } from "react";
import dayjs from "dayjs";
import { Alert, App, Button, DatePicker, Drawer, Empty, Input, Modal, Radio, Select, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { EditOutlined } from "@ant-design/icons";
import { useAdjust, useDriverAccounts, useLedgerMovements } from "./api";
import type { DriverAccount, LedgerMovement, LedgerRubric } from "./types";
import { Kpi, Kpis } from "@/components/finance/Kpi";
import { Amount } from "@/components/finance/Amount";
import { MoneyInput } from "@/components/inputs";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

/**
 * Driver accounts (desktop DriverAccountsScreen): what each driver owes, by rubric. A shortage comes from the daily
 * point, a surplus compensates it; manual adjustments are the owner's.
 */
export function DriverAccountsTab() {
    const accounts = useDriverAccounts();
    const [selected, setSelected] = useState<DriverAccount | null>(null);
    const data = accounts.data;

    const money = (v: number, a: DriverAccount) => formatMoney(v, a.currency);
    const columns: TableColumnsType<DriverAccount> = [
        { title: t("ledger.driver"), dataIndex: "driverName", render: (v: string, a) => (
                <Space size={6}><Typography.Text strong>{v}</Typography.Text>{a.status !== "ACTIVE" && <Tag>{t(`enum.DriverStatus.${a.status}`)}</Tag>}</Space>
            ) },
        { title: t("enum.LedgerRubric.SHORTAGE"), dataIndex: "shortage", align: "right", render: (v: number, a) => money(v, a) },
        { title: t("enum.LedgerRubric.ADVANCE"), dataIndex: "advance", align: "right", render: (v: number, a) => money(v, a) },
        { title: t("enum.LedgerRubric.OTHER_DEBT"), dataIndex: "otherDebt", align: "right", render: (v: number, a) => money(v, a) },
        { title: t("ledger.credit"), dataIndex: "credit", align: "right",
            render: (v: number, a) => (v > 0 ? <Typography.Text type="success">{money(v, a)}</Typography.Text> : t("common.none")) },
        { title: t("ledger.totalDue"), dataIndex: "totalDue", align: "right",
            render: (v: number, a) => <Typography.Text strong type={v > 0 ? "danger" : undefined}>{money(v, a)}</Typography.Text> },
    ];

    return (
        <>
            {data && (
                <Kpis>
                    <Kpi label={t("ledger.kpi.totalDue")} value={formatMoney(data.totalDue, data.currency)}
                         caption={t("ledger.kpi.totalDue.caption", data.debtors)} tone={data.totalDue > 0 ? "negative" : undefined} />
                </Kpis>
            )}
            <Typography.Paragraph type="secondary">{t("ledger.hint")}</Typography.Paragraph>
            {accounts.error ? <Alert type="error" showIcon title={errorMessage(accounts.error)} /> : (
                <Table<DriverAccount> rowKey="driverId" size="middle" columns={columns} dataSource={data?.rows ?? []}
                                      loading={accounts.isPending || accounts.isFetching} pagination={{ pageSize: 50, hideOnSinglePage: true }}
                                      scroll={{ x: 900 }} onRow={(a) => ({ onClick: () => setSelected(a), style: { cursor: "pointer" } })}
                                      locale={{ emptyText: <Empty description={t("ledger.empty.text")} /> }} />
            )}
            <MovementsDrawer account={selected} onClose={() => setSelected(null)} />
        </>
    );
}

function MovementsDrawer({ account, onClose }: { account: DriverAccount | null; onClose: () => void }) {
    const movements = useLedgerMovements(account?.driverId ?? null);
    const { editable } = useModuleAccess("TREASURY_CONTROL");
    const [adjusting, setAdjusting] = useState(false);
    const columns: TableColumnsType<LedgerMovement> = [
        { title: t("ledger.date"), dataIndex: "date", render: (v: string) => formatDate(v), width: 100 },
        { title: t("ledger.rubric"), dataIndex: "rubric", render: (v: LedgerRubric) => t(`enum.LedgerRubric.${v}`) },
        { title: t("ledger.label"), dataIndex: "label", render: (v: string, m) => (
                <Space orientation="vertical" size={0}>
                    <span>{v}</span>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>{t(`enum.LedgerSource.${m.source}`)} · {m.userName}</Typography.Text>
                </Space>
            ) },
        { title: t("ledger.amount"), dataIndex: "amount", align: "right",
            render: (v: number) => <Amount value={v} currency={account?.currency ?? "XAF"} signed /> },
    ];
    return (
        <Drawer open={account !== null} onClose={onClose} size={640} destroyOnHidden
                title={account ? t("ledger.detail", account.driverName) : ""}
                extra={editable && <Button icon={<EditOutlined />} onClick={() => setAdjusting(true)}>{t("ledger.adjust")}</Button>}>
            {account && (
                <Kpis>
                    <Kpi label={t("ledger.totalDue")} value={formatMoney(account.totalDue, account.currency)}
                         tone={account.totalDue > 0 ? "negative" : undefined} />
                    <Kpi label={t("ledger.credit")} value={formatMoney(account.credit, account.currency)} />
                </Kpis>
            )}
            <Table<LedgerMovement> rowKey="id" size="small" columns={columns} dataSource={movements.data ?? []}
                                   loading={movements.isPending} pagination={{ pageSize: 20, hideOnSinglePage: true }}
                                   locale={{ emptyText: <Empty description={t("ledger.movements.empty")} /> }} />
            <AdjustModal account={adjusting ? account : null} onClose={() => setAdjusting(false)} />
        </Drawer>
    );
}

/** Manual movement (owner): debt noted, discount granted, shortage corrected. Advances go through payroll. */
function AdjustModal({ account, onClose }: { account: DriverAccount | null; onClose: () => void }) {
    const { message } = App.useApp();
    const adjust = useAdjust();
    const [rubric, setRubric] = useState<LedgerRubric>("OTHER_DEBT");
    const [way, setWay] = useState<"increase" | "decrease">("increase");
    const [amount, setAmount] = useState<number | null>(null);
    const [date, setDate] = useState(dayjs());
    const [label, setLabel] = useState("");
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (account) {
            setRubric("OTHER_DEBT");
            setWay("increase");
            setAmount(null);
            setDate(dayjs());
            setLabel("");
            setError(null);
        }
    }, [account]);

    const submit = async () => {
        if (!account || amount === null) return;
        setError(null);
        try {
            await adjust.mutateAsync({ driverId: account.driverId, request: {
                    date: date.format(API_DATE_FORMAT), rubric, amount: way === "increase" ? amount : -amount,
                    label: label.trim() === "" ? null : label,
                } });
            void message.success(t("ledger.adjusted"));
            onClose();
        } catch (e) {
            setError(e instanceof ApiError && e.fieldErrors.length > 0
                ? e.fieldErrors.map((f) => t(f.messageKey, ...f.args)).join(" ") : errorMessage(e));
        }
    };

    return (
        <Modal open={account !== null} title={t("ledger.adjust")} okText={t("common.save")} cancelText={t("common.cancel")}
               onCancel={onClose} onOk={() => void submit()} destroyOnHidden
               okButtonProps={{ loading: adjust.isPending, disabled: amount === null || amount <= 0 || label.trim() === "" }}>
            <Typography.Paragraph type="secondary">{t("ledger.adjust.subtitle")}</Typography.Paragraph>
            <Space orientation="vertical" size={12} style={{ width: "100%" }}>
                <div>
                    <Typography.Text strong>{t("ledger.rubric")}</Typography.Text>
                    <Select style={{ width: "100%" }} value={rubric} onChange={setRubric}
                            options={(["SHORTAGE", "OTHER_DEBT"] as const).map((r) => ({ value: r, label: t(`enum.LedgerRubric.${r}`) }))} />
                    <Typography.Text type="secondary">{t("ledger.rubric.help")}</Typography.Text>
                </div>
                <Radio.Group value={way} onChange={(e) => setWay(e.target.value)} options={[
                    { value: "increase", label: t("ledger.way.increase") }, { value: "decrease", label: t("ledger.way.decrease") }]} />
                <div>
                    <Typography.Text strong>{t("ledger.amount")}</Typography.Text>
                    <MoneyInput value={amount} onChange={setAmount} />
                </div>
                <div>
                    <Typography.Text strong>{t("ledger.date")}</Typography.Text>
                    <DatePicker value={date} format={DATE_FORMAT} allowClear={false} style={{ width: "100%" }}
                                disabledDate={(d) => d.isAfter(dayjs(), "day")} onChange={(d) => d && setDate(d)} />
                </div>
                <div>
                    <Typography.Text strong>{t("ledger.label")}</Typography.Text>
                    <Input value={label} maxLength={200} onChange={(e) => setLabel(e.target.value)} />
                    <Typography.Text type="secondary">{t("ledger.label.help")}</Typography.Text>
                </div>
                {error && <Alert type="error" showIcon title={error} />}
            </Space>
        </Modal>
    );
}
