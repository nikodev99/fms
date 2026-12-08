import { useEffect, useState, type ReactNode } from "react";
import { Alert, Input, Modal } from "antd";
import { ApiError } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

interface Props {
    open: boolean;
    title: ReactNode;
    text: ReactNode;
    okText: string;
    placeholder?: string;
    danger?: boolean;
    onClose: () => void;
    /** Resolves when done; a rejection shows the server's message in the dialog. */
    onSubmit: (reason: string) => Promise<unknown>;
}

/**
 * Action that needs a reason and cannot be undone silently: reversal, credit note, reopening of a closing. The reason
 * goes to the audit journal (and, for a reversal, to the label of the opposite entry).
 */
export function ReasonModal({ open, title, text, okText, placeholder, danger = true, onClose, onSubmit }: Props) {
    const [reason, setReason] = useState("");
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        if (open) {
            setReason("");
            setError(null);
        }
    }, [open]);

    const submit = async () => {
        setBusy(true);
        setError(null);
        try {
            await onSubmit(reason.trim());
            onClose();
        } catch (e) {
            const fieldError = e instanceof ApiError ? e.fieldErrors[0] : undefined;
            setError(fieldError ? t(fieldError.messageKey, ...fieldError.args) : errorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    return (
        <Modal
            open={open}
            title={title}
            okText={okText}
            okButtonProps={{ danger, loading: busy, disabled: reason.trim() === "" }}
            cancelText={t("common.close")}
            onOk={() => void submit()}
            onCancel={onClose}
            destroyOnHidden
        >
            <div style={{ marginBottom: 12 }}>{text}</div>
            <Input.TextArea value={reason} onChange={(e) => setReason(e.target.value)} rows={3} maxLength={300} showCount
                            placeholder={placeholder ?? t("finance.reason")} autoFocus />
            {error && <Alert type="error" showIcon style={{ marginTop: 12 }} title={error} />}
        </Modal>
    );
}
