import { useEffect, useMemo } from "react";
import { Button, Typography } from "antd";
import { t } from "@/i18n/t.ts";

const COLORS = ["#1d5bb8", "#12805c", "#f5b301", "#c8321f", "#6ea4ea", "#8a3fb0"];
const REDIRECT_MS = 4500;

interface Props {
    planName: string;
    invoiceNumber: string | null;
    onDone: () => void;
}

/**
 * Shown when a payment is confirmed: check mark drawn, confetti, then the dashboard. Pieces are decided once
 * (no re-shuffle on re-render); with "reduce motion" the confetti is hidden by CSS.
 */
export function Celebration({ planName, invoiceNumber, onDone }: Props) {
    const pieces = useMemo(
        () =>
            Array.from({ length: 60 }, (_, i) => ({
                left: Math.random() * 100,
                delay: Math.random() * 0.9,
                duration: 2.4 + Math.random() * 1.8,
                size: 6 + Math.random() * 7,
                rotate: Math.random() * 360,
                drift: (Math.random() - 0.5) * 160,
                color: COLORS[i % COLORS.length],
                round: i % 3 === 0,
            })),
        [],
    );

    useEffect(() => {
        const id = window.setTimeout(onDone, REDIRECT_MS);
        return () => window.clearTimeout(id);
    }, [onDone]);

    return (
        <div className="fms-celebrate" role="dialog" aria-modal="true" aria-labelledby="fms-celebrate-title">
            <div className="fms-confetti" aria-hidden="true">
                {pieces.map((p, i) => (
                    <span
                        key={i}
                        style={{
                            left: `${p.left}%`,
                            width: p.size,
                            height: p.round ? p.size : p.size * 0.45,
                            borderRadius: p.round ? "50%" : 2,
                            background: p.color,
                            animationDelay: `${p.delay}s`,
                            animationDuration: `${p.duration}s`,
                            ["--drift" as string]: `${p.drift}px`,
                            ["--spin" as string]: `${p.rotate + 540}deg`,
                        }}
                    />
                ))}
            </div>
            <div className="fms-celebrate-card">
                <svg className="fms-check" viewBox="0 0 64 64" aria-hidden="true">
                    <circle className="fms-check-circle" cx="32" cy="32" r="29" />
                    <path className="fms-check-mark" d="M19 33.5 L28 42 L45 23" />
                </svg>
                <Typography.Title level={2} id="fms-celebrate-title" style={{ marginBottom: 8 }}>
                    {t("celebrate.title")}
                </Typography.Title>
                <Typography.Paragraph style={{ fontSize: 16 }}>{t("celebrate.text", planName)}</Typography.Paragraph>
                {invoiceNumber && (
                    <Typography.Paragraph type="secondary">{t("celebrate.invoice", invoiceNumber)}</Typography.Paragraph>
                )}
                <Button type="primary" size="large" onClick={onDone} autoFocus>
                    {t("celebrate.go")}
                </Button>
                <div className="fms-celebrate-progress" style={{ animationDuration: `${REDIRECT_MS}ms` }} />
            </div>
        </div>
    );
}
