import { useEffect, useState, type ReactNode } from "react";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, DatePicker, Form, Input, Modal, Select, Typography } from "antd";
import { useAccounts } from "@/features/treasury/api";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT, formatMoney } from "@/lib/format";
import { t } from "@/i18n/t";

export interface PaymentValues {
    accountId: number | null;
    date: string | null;
    reference: string | null;
}

interface Props {
    open: boolean;
    title: ReactNode;
    /** What is paid (shown above the fields). */
    text: ReactNode;
    amount: number;
    currency: string;
    /** Labels of the fields; defaults: account debited, date of the payment, reference. */
    accountLabel?: string;
    referenceHelp?: string;
    /** Further fields of the caller, below the reference (e.g. which fund pays an instalment). */
    extra?: ReactNode;
    onClose: () => void;
    /** Resolves when recorded; a rejection shows the server's message in the dialog. */
    onSubmit: (values: PaymentValues) => Promise<unknown>;
}

/**
 * Records a payment made outside the application (cash, transfer, Mobile Money app) as an outflow of an account:
 * salary, loan instalment. The amount is fixed by the server; only the account, the date and a reference are asked.
 */
export function PaymentModal({ open, title, text, amount, currency, accountLabel, referenceHelp, extra, onClose, onSubmit }: Props) {
    const accounts = useAccounts();
    const [accountId, setAccountId] = useState<number | null>(null);
    const [date, setDate] = useState<Dayjs | null>(dayjs());
    const [reference, setReference] = useState("");
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        if (open) {
            setAccountId(null);
            setDate(dayjs());
            setReference("");
            setError(null);
        }
    }, [open]);

    const submit = async () => {
        if (accountId === null || date === null) {
            setError(t("payment.required"));
            return;
        }
        setBusy(true);
        setError(null);
        try {
            await onSubmit({ accountId, date: date.format(API_DATE_FORMAT), reference: reference.trim() === "" ? null : reference.trim() });
            onClose();
        } catch (e) {
            setError(errorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    return (
        <Modal open={open} title={title} onCancel={onClose} onOk={() => void submit()} okText={t("payment.record")}
               confirmLoading={busy} destroyOnHidden>
            <Typography.Paragraph>{text}</Typography.Paragraph>
            <Typography.Paragraph strong style={{ fontSize: 18 }}>{formatMoney(amount, currency)}</Typography.Paragraph>
            {error && <Alert type="error" showIcon style={{ marginBottom: 12 }} title={error} />}
            <Form layout="vertical">
                <Form.Item label={accountLabel ?? t("payment.account")} required>
                    <Select value={accountId ?? undefined} onChange={(v: number) => setAccountId(v)} loading={accounts.isPending}
                            options={(accounts.data?.accounts ?? []).filter((a) => a.active).map((a) => ({
                                value: a.id, label: `${a.name} · ${formatMoney(a.balance, a.currency)}`,
                            }))} />
                </Form.Item>
                <Form.Item label={t("payment.date")} required>
                    <DatePicker value={date} onChange={setDate} format={DATE_FORMAT} style={{ width: "100%" }}
                                disabledDate={(d) => d.isAfter(dayjs(), "day")} />
                </Form.Item>
                <Form.Item label={t("payment.reference")} help={referenceHelp}>
                    <Input value={reference} onChange={(e) => setReference(e.target.value)} maxLength={60} />
                </Form.Item>
                {extra}
            </Form>
        </Modal>
    );
}
