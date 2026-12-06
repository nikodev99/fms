import type { ReactNode } from "react";
import { Outlet } from "@tanstack/react-router";
import { CheckCircleFilled } from "@ant-design/icons";
import { Typography } from "antd";
import { Logo } from "@/app/layout/Logo";
import { t } from "@/i18n/t";

/** Public pages (sign-in, sign-up, password): brand panel on wide screens, the form on the right. */
export function AuthLayout() {
    return (
        <div className="fms-auth">
            <aside className="fms-auth-brand">
                {/* 44 px beside the form, 34 px when the panel becomes a band above it (_auth.scss, $bp-medium) */}
                <Logo collapsed={false} size={44} sizes="(max-width: 860px) 34px, 44px" />
                <div className="fms-auth-brand-body">
                    <h1>{t("auth.brand.tagline")}</h1>
                    <ul>
                        {["auth.brand.point1", "auth.brand.point2", "auth.brand.point3"].map((key) => (
                            <li key={key}>
                                <CheckCircleFilled /> {t(key)}
                            </li>
                        ))}
                    </ul>
                </div>
                <span className="fms-auth-brand-foot">Global Underscore · Brazzaville</span>
            </aside>
            <main className="fms-auth-main">
                <div className="fms-auth-card">
                    <Outlet />
                </div>
            </main>
        </div>
    );
}

export function AuthHeading({ title, subtitle }: { title: string; subtitle?: ReactNode }) {
    return (
        <div className="fms-auth-heading">
            <Typography.Title level={3}>{title}</Typography.Title>
            {subtitle && <Typography.Paragraph type="secondary">{subtitle}</Typography.Paragraph>}
        </div>
    );
}
