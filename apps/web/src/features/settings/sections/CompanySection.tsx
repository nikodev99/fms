import { useEffect, useState } from "react";
import { Alert, App, Button, Col, Image, Input, Row, Space, Typography, Upload } from "antd";
import { DeleteOutlined, UploadOutlined } from "@ant-design/icons";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useSettingsSection, SettingsCard } from "../SettingsForm";
import { useSectionAccess } from "../access";
import { settingsKeys, type CompanyForm } from "../api";
import { Field } from "@/components/Field.tsx";
import { api } from "@/lib/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { getSession, updateMe } from "@/lib/session.ts";
import { t } from "@/i18n/t.ts";

type Values = Omit<CompanyForm, "version" | "hasLogo">;
const FIELDS = ["name", "legalForm", "rccm", "niu", "address", "city", "phone", "email"] as const;
const LOGO_MAX = 2 * 1024 * 1024;
const blank = (v: string | null) => (v === null || v.trim() === "" ? null : v);

/** Settings › General › Company: identity printed on documents, and the logo (desktop CompanySection). */
export function CompanySection() {
    const state = useSettingsSection<CompanyForm, Values>({
        name: "company",
        section: "COMPANY",
        toValues: (f) => ({ name: f.name ?? "", legalForm: f.legalForm ?? "", rccm: f.rccm ?? "", niu: f.niu ?? "",
            address: f.address ?? "", city: f.city ?? "", phone: f.phone ?? "", email: f.email ?? "" }),
        toBody: (v, loaded) => ({ version: loaded.version, name: blank(v.name), legalForm: blank(v.legalForm),
            rccm: blank(v.rccm), niu: blank(v.niu), address: blank(v.address), city: blank(v.city), phone: blank(v.phone),
            email: blank(v.email) }),
        fields: FIELDS,
        savedKey: "company.saved",
    });
    const { control } = state.form;

    // The company name is also the organisation name shown in the application.
    useEffect(() => {
        const me = getSession().me;
        const name = state.loaded?.name;
        if (me && name && me.organisation.name !== name) {
            updateMe({ ...me, organisation: { ...me.organisation, name } });
        }
    }, [state.loaded?.name]);

    const text = (name: (typeof FIELDS)[number], label: string, max: number, extra?: { placeholder?: string; required?: boolean }) => (
        <Field control={control} name={name} label={label} required={extra?.required}>
            {(f) => <Input {...f} value={f.value ?? ""} id={name} maxLength={max} placeholder={extra?.placeholder} />}
        </Field>
    );

    return (
        <SettingsCard titleKey="settings.company" descriptionKey="company.description" section="COMPANY" state={state}>
            <Row gutter={16}>
                <Col xs={24} md={12}>{text("name", t("company.name"), 100, { required: true })}</Col>
                <Col xs={24} md={12}>{text("legalForm", t("company.legalForm"), 40, { placeholder: t("company.legalForm.prompt") })}</Col>
                <Col xs={24} md={12}>{text("rccm", t("company.rccm"), 40)}</Col>
                <Col xs={24} md={12}>{text("niu", t("company.niu"), 40)}</Col>
                <Col xs={24}>{text("address", t("company.address"), 200)}</Col>
                <Col xs={24} md={8}>{text("city", t("company.city"), 40)}</Col>
                <Col xs={24} md={8}>{text("phone", t("company.phone"), 20)}</Col>
                <Col xs={24} md={8}>{text("email", t("company.email"), 100)}</Col>
            </Row>
            <LogoBlock hasLogo={state.loaded?.hasLogo ?? false} />
        </SettingsCard>
    );
}

/** The logo is read through the API (access token): it has no public address. */
function LogoBlock({ hasLogo }: { hasLogo: boolean }) {
    const { message } = App.useApp();
    const client = useQueryClient();
    const { editable } = useSectionAccess("COMPANY");
    const [error, setError] = useState<string | null>(null);
    const [busy, setBusy] = useState(false);
    const logo = useQuery({
        queryKey: ["settings", "company", "logo", hasLogo],
        enabled: hasLogo,
        queryFn: async () => URL.createObjectURL(await api<Blob>("/api/settings/company/logo", { responseType: "blob" })),
    });

    useEffect(() => () => {
        if (logo.data) URL.revokeObjectURL(logo.data);
    }, [logo.data]);

    const refresh = (saved: CompanyForm) => {
        client.setQueryData(settingsKeys.form("company"), saved);
        void client.invalidateQueries({ queryKey: ["settings", "company", "logo"] });
    };

    const upload = async (file: File) => {
        setError(null);
        if (!["image/png", "image/jpeg"].includes(file.type)) {
            setError(t("company.logo.format"));
            return;
        }
        if (file.size > LOGO_MAX) {
            setError(t("company.logo.tooLarge"));
            return;
        }
        setBusy(true);
        try {
            refresh(await api<CompanyForm>("/api/settings/company/logo", { method: "PUT", data: file,
                headers: { "Content-Type": file.type } }));
            void message.success(t("company.logo.saved"));
        } catch (e) {
            setError(errorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    const removeLogo = async () => {
        setBusy(true);
        setError(null);
        try {
            refresh(await api<CompanyForm>("/api/settings/company/logo", { method: "DELETE" }));
        } catch (e) {
            setError(errorMessage(e));
        } finally {
            setBusy(false);
        }
    };

    return (
        <div className="fms-logo-block">
            <div className="fms-form-section">{t("company.logo")}</div>
            {error && <Alert type="error" showIcon style={{ marginBottom: 12 }} title={error} />}
            <div className="fms-logo-row">
                <div className="fms-logo-frame">
                    {hasLogo && logo.data
                        ? <Image src={logo.data} alt={t("company.logo")} preview={false} />
                        : <Typography.Text type="secondary">{t("company.logo.none")}</Typography.Text>}
                </div>
                {editable && (
                    <Space orientation="vertical">
                        <Upload accept="image/png,image/jpeg" showUploadList={false} disabled={busy}
                                beforeUpload={(file) => { void upload(file); return false; }}>
                            <Button icon={<UploadOutlined />} loading={busy}>{t("company.logo.choose")}</Button>
                        </Upload>
                        {hasLogo && <Button icon={<DeleteOutlined />} onClick={() => void removeLogo()} disabled={busy}>{t("company.logo.remove")}</Button>}
                        <Typography.Text type="secondary" className="fms-help">{t("company.logo.helpWeb")}</Typography.Text>
                    </Space>
                )}
            </div>
        </div>
    );
}
