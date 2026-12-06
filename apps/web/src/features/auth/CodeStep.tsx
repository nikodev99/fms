import { useRef, useState } from "react";
import { Alert, Button, Input, Space, Typography } from "antd";
import { MailOutlined } from "@ant-design/icons";
import type { CodeChallenge } from "@/lib/session.ts";
import { ApiError } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { useCountdown } from "@/lib/useCountdown.ts";
import { t } from "@/i18n/t.ts";

interface Props {
    challenge: CodeChallenge;
    /** Sentence shown above the input, given the masked address. */
    text: (maskedEmail: string) => string;
    submitLabel?: string;
    /** Throws the ApiError of a refusal. */
    onSubmit: (code: string) => Promise<void>;
    onResend: () => Promise<CodeChallenge>;
    onBack?: () => void;
    backLabel?: string;
}

/** Six-digit code sent by e-mail: second step of the login, and confirmation when turning 2FA on. */
export function CodeStep({ challenge: initial, text, submitLabel, onSubmit, onResend, onBack, backLabel }: Props) {
    const [challenge, setChallenge] = useState(initial);
    const [code, setCode] = useState("");
    const [error, setError] = useState<string | null>(null);
    const [info, setInfo] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);
    const [dead, setDead] = useState(false);
    const resendIn = useCountdown(challenge.resendAt);
    /** Synchronous guard: the OTP input and the button can fire together, and each wrong try is counted. */
    const inFlight = useRef(false);

    const submit = async (value: string) => {
        if (value.length !== 6 || inFlight.current) {
            return;
        }
        inFlight.current = true;
        setBusy(true);
        setError(null);
        setInfo(null);
        try {
            await onSubmit(value);
        } catch (e) {
            setError(errorMessage(e));
            setCode("");
            if (e instanceof ApiError && ["code_expired", "too_many_codes", "account_locked"].includes(e.code ?? "")) {
                setDead(true);
            }
        } finally {
            inFlight.current = false;
            setBusy(false);
        }
    };

    const resend = async () => {
        setError(null);
        try {
            setChallenge(await onResend());
            setCode("");
            setInfo(t("auth.code.resent"));
        } catch (e) {
            setError(errorMessage(e));
            if (e instanceof ApiError && e.code !== "too_soon") {
                setDead(true);
            }
        }
    };

    return (
        <Space orientation="vertical" size={16} style={{ width: "100%" }}>
            <div className="fms-code-intro">
                <MailOutlined />
                <Typography.Text>{text(challenge.maskedEmail)}</Typography.Text>
            </div>
            {error && <Alert type="error" showIcon title={error} />}
            {info && !error && <Alert type="success" showIcon title={info} />}
            {!dead && (
                <>
                    <Input.OTP
                        length={6}
                        size="large"
                        value={code}
                        autoComplete="one-time-code"
                        formatter={(v) => v.replace(/\D/g, "")}
                        onChange={(value) => {
                            setCode(value);
                            void submit(value);
                        }}
                        disabled={busy}
                        aria-label={t("auth.code.title")}
                    />
                    <Typography.Text type="secondary" style={{ fontSize: 13 }}>
                        {t("auth.code.validity")}
                    </Typography.Text>
                    <Button type="primary" size="large" block loading={busy} disabled={code.length !== 6}
                            onClick={() => void submit(code)}>
                        {submitLabel ?? t("auth.code.submit")}
                    </Button>
                    <Button type="link" disabled={resendIn > 0} onClick={() => void resend()} style={{ padding: 0 }}>
                        {resendIn > 0 ? t("auth.code.resendIn", resendIn) : t("auth.code.resend")}
                    </Button>
                </>
            )}
            {onBack && (
                <Button type={dead ? "primary" : "link"} block={dead} onClick={onBack} style={dead ? undefined : { padding: 0 }}>
                    {backLabel ?? t("auth.code.back")}
                </Button>
            )}
        </Space>
    );
}
