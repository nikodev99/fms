import { useEffect, useMemo, useState } from "react";
import dayjs from "dayjs";
import { Alert, App, Button, DatePicker, Input, Modal, Select, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { WalletOutlined } from "@ant-design/icons";
import type { MaintenanceEvent } from "./types";
import { useAccounts, usePay, usePayments } from "../treasury/api";
import type { Transaction } from "../treasury/types";
import { Amount } from "@/components/finance/Amount";
import { MoneyInput } from "@/components/inputs";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

/**
 * Payment of an intervention (ADR SaaS-006): outflows "Maintenance and repairs" linked to it, never beyond the cost.
 * Paid by the cash desk, the accountant or the owner; a wrong payment is reversed in Transactions (owner).
 */
export function PaymentSection({ event }: { event: MaintenanceEvent }) {
    const payments = usePayments(event.id);
    const { editable } = useModuleAccess("TREASURY");
    const [paying, setPaying] = useState(false);
    const columns: TableColumnsType<Transaction> = [
        { title: t("transaction.date"), dataIndex: "date", render: (v: string) => formatDate(v) },
        { title: t("transaction.account"), dataIndex: "accountName" },
        { title: t("transaction.reference"), dataIndex: "reference", render: (v: string | null) => v ?? t("common.none") },
        { title: t("transaction.amount"), key: "amount", align: "right", render: (_, x) => (
                <Amount value={x.direction === "OUTFLOW" ? x.amount : -x.amount} currency={x.currency}
                        strike={x.reversedById !== null} />
            ) },
        { title: "", key: "state", render: (_, x) => x.reversalOfId !== null ? <Tag color="purple">{t("transaction.state.reversal")}</Tag>
                : x.reversedById !== null ? <Tag>{t("transaction.state.reversed")}</Tag> : null },
    ];
    return (
        <>
            <div className="fms-form-section">{t("payment.section")}</div>
            <Space wrap style={{ marginBottom: 8 }}>
                <Typography.Text>{t("payment.paid", formatMoney(event.paid, event.currency))}</Typography.Text>
                {event.remaining > 0
                    ? <Tag color="gold">{t("payment.remaining", formatMoney(event.remaining, event.currency))}</Tag>
                    : <Tag color="green">{t("payment.done")}</Tag>}
                {editable && event.remaining > 0 && (
                    <Button size="small" type="primary" icon={<WalletOutlined />} onClick={() => setPaying(true)}>{t("payment.pay")}</Button>
                )}
            </Space>
            {(payments.data?.length ?? 0) > 0 && (
                <Table<Transaction> rowKey="id" size="small" columns={columns} dataSource={payments.data} pagination={false} />
            )}
            <PaymentModal event={paying ? event : null} onClose={() => setPaying(false)} />
        </>
    );
}

function PaymentModal({ event, onClose }: { event: MaintenanceEvent | null; onClose: () => void }) {
    const { message } = App.useApp();
    const pay = usePay();
    const accounts = useAccounts();
    const [accountId, setAccountId] = useState<number | null>(null);
    const [amount, setAmount] = useState<number | null>(null);
    const [date, setDate] = useState(dayjs());
    const [reference, setReference] = useState("");
    const [error, setError] = useState<string | null>(null);
    const options = useMemo(() => (accounts.data?.accounts ?? []).filter((a) => a.active)
        .map((a) => ({ value: a.id, label: `${a.name} · ${formatMoney(a.balance, a.currency)}` })), [accounts.data]);

    useEffect(() => {
        if (event) {
            setAccountId((accounts.data?.accounts ?? []).find((a) => a.type === "CASH" && a.active)?.id ?? null);
            setAmount(event.remaining);
            setDate(dayjs());
            setReference("");
            setError(null);
        }
    }, [event]);

    const submit = async () => {
        if (!event) return;
        setError(null);
        try {
            await pay.mutateAsync({ eventId: event.id, request: { accountId, amount, date: date.format(API_DATE_FORMAT),
                    reference: reference.trim() === "" ? null : reference } });
            void message.success(t("payment.recorded"));
            onClose();
        } catch (e) {
            setError(e instanceof ApiError && e.fieldErrors.length > 0
                ? e.fieldErrors.map((f) => t(f.messageKey, ...f.args)).join(" ") : errorMessage(e));
        }
    };

    return (
        <Modal open={event !== null} title={t("payment.title", event?.registration ?? "")} okText={t("payment.pay")}
               cancelText={t("common.cancel")} onCancel={onClose} onOk={() => void submit()} destroyOnHidden
               okButtonProps={{ loading: pay.isPending, disabled: accountId === null || amount === null || amount <= 0 }}>
            {event && <Typography.Paragraph type="secondary">{t("payment.text", formatMoney(event.remaining, event.currency))}</Typography.Paragraph>}
            <Space orientation="vertical" size={12} style={{ width: "100%" }}>
                <div>
                    <Typography.Text strong>{t("transaction.account")}</Typography.Text>
                    <Select style={{ width: "100%" }} value={accountId ?? undefined} onChange={setAccountId} options={options} />
                </div>
                <div>
                    <Typography.Text strong>{t("transaction.amount")}</Typography.Text>
                    <MoneyInput value={amount} onChange={setAmount} />
                </div>
                <div>
                    <Typography.Text strong>{t("transaction.date")}</Typography.Text>
                    <DatePicker value={date} format={DATE_FORMAT} allowClear={false} style={{ width: "100%" }}
                                disabledDate={(d) => d.isAfter(dayjs(), "day")} onChange={(d) => d && setDate(d)} />
                </div>
                <div>
                    <Typography.Text strong>{t("transaction.reference")}</Typography.Text>
                    <Input value={reference} maxLength={60} onChange={(e) => setReference(e.target.value)} />
                    <Typography.Text type="secondary">{t("transaction.reference.help")}</Typography.Text>
                </div>
                {error && <Alert type="error" showIcon title={error} />}
            </Space>
        </Modal>
    );
}
