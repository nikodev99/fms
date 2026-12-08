import { useEffect, useMemo, useState } from "react";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import dayjs, { type Dayjs } from "dayjs";
import { Alert, App, Button, Col, DatePicker, Input, Popconfirm, Row, Select, Tag, Typography, Upload } from "antd";
import { DeleteOutlined, FileOutlined, PaperClipOutlined, RedoOutlined } from "@ant-design/icons";
import {
    openFile, useAttachFile, useDeleteDocument, useDetachFile, useDocumentHistory, useDocumentTypes, useSaveDocument,
    type DocumentAction,
} from "./api";
import { ACCEPTED_FILES, MAX_FILE_BYTES, type ComplianceRow, type DocumentRequest, type FleetDocument } from "./types";
import type { DocumentSubject } from "../settings/api";
import { useDrivers } from "../drivers/api";
import { useVehicles } from "../vehicles/api";
import { Field } from "@/components/Field";
import { FormDrawer } from "@/components/fleet/FormDrawer";
import { useModuleAccess } from "@/components/fleet/access";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { API_DATE_FORMAT, DATE_FORMAT, formatDate } from "@/lib/format";
import { t } from "@/i18n/t";

const required = t("validation.required");

const schema = z.object({
    subject: z.enum(["VEHICLE", "DRIVER"]),
    ownerId: z.number().nullable().refine((v) => v !== null, required),
    typeId: z.number().nullable().refine((v) => v !== null, required),
    number: z.string(),
    issuer: z.string(),
    issuedOn: z.custom<Dayjs | null>(),
    expiresOn: z.custom<Dayjs | null>(),
    notes: z.string(),
});

type Values = z.input<typeof schema>;
type Valid = z.output<typeof schema>;
const FIELDS = Object.keys(schema.shape);

export type DocumentTarget =
    | { mode: "create"; row: ComplianceRow | null }
    | { mode: "edit"; row: ComplianceRow; document: FleetDocument }
    | { mode: "renew"; row: ComplianceRow; document: FleetDocument };

function sizeLabel(bytes: number): string {
    return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} Ko` : `${(bytes / 1024 / 1024).toFixed(1).replace(".", ",")} Mo`;
}

interface Props {
    target: DocumentTarget | null;
    onClose: () => void;
    onChange: (target: DocumentTarget | null) => void;
}

/**
 * A document of a vehicle or a driver: record a missing one, correct the current one, renew it (the old one stays in
 * the history), attach scans and photos, delete one typed by mistake (its predecessor becomes current again).
 */
export function DocumentDrawer({ target, onClose, onChange }: Props) {
    const { message, modal } = App.useApp();
    const save = useSaveDocument();
    const remove = useDeleteDocument();
    const attach = useAttachFile();
    const detach = useDetachFile();
    const types = useDocumentTypes();
    const vehicles = useVehicles({});
    const drivers = useDrivers();
    const { editable } = useModuleAccess();
    const [errors, setErrors] = useState<string[]>([]);
    const form = useForm<Values, unknown, Valid>({ resolver: zodResolver(schema) });
    const { control } = form;
    const subject = form.watch("subject");
    const open = target !== null;
    const doc = target && target.mode !== "create" ? target.document : null;
    const fixedOwner = target !== null && target.row !== null;
    const history = useDocumentHistory(target?.row?.subject ?? "VEHICLE", target?.row?.ownerId ?? 0,
        target?.row?.typeId ?? 0, open && target?.mode === "edit");

    useEffect(() => {
        if (!target) {
            return;
        }
        setErrors([]);
        const renew = target.mode === "renew";
        const d = target.mode === "edit" ? target.document : null;
        form.reset({
            subject: target.row?.subject ?? "VEHICLE",
            ownerId: target.row?.ownerId ?? null,
            typeId: target.row?.typeId ?? null,
            number: d?.number ?? "",
            issuer: d?.issuer ?? (renew ? target.document.issuer ?? "" : ""),
            issuedOn: d?.issuedOn ? dayjs(d.issuedOn) : null,
            expiresOn: d?.expiresOn ? dayjs(d.expiresOn) : null,
            notes: d?.notes ?? "",
        });
    }, [target]);

    const ownerOptions = useMemo(() => subject === "VEHICLE"
            ? (vehicles.data ?? []).filter((v) => v.status !== "SOLD" && v.status !== "INACTIVE")
                .map((v) => ({ value: v.id, label: v.registration }))
            : (drivers.data ?? []).filter((d) => d.status !== "LEFT").map((d) => ({ value: d.id, label: d.displayName })),
        [subject, vehicles.data, drivers.data]);
    const typeOptions = useMemo(() => (types.data ?? [])
        .filter((x) => x.subject === subject && (x.active || x.id === target?.row?.typeId))
        .map((x) => ({ value: x.id, label: x.name })), [types.data, subject, target]);

    const submit = form.handleSubmit(async (v) => {
        if (!target) {
            return;
        }
        setErrors([]);
        const text = (s: string) => (s.trim() === "" ? null : s);
        const action: DocumentAction = target.mode === "create" ? { kind: "create" }
            : target.mode === "edit" ? { kind: "update", id: target.document.id } : { kind: "renew", id: target.document.id };
        const request: DocumentRequest = {
            version: target.mode === "create" ? undefined : target.document.version,
            typeId: v.typeId as number,
            subject: v.subject as DocumentSubject,
            ownerId: v.ownerId as number,
            number: text(v.number),
            issuer: text(v.issuer),
            issuedOn: v.issuedOn ? v.issuedOn.format(API_DATE_FORMAT) : null,
            expiresOn: v.expiresOn ? v.expiresOn.format(API_DATE_FORMAT) : null,
            notes: text(v.notes),
        };
        try {
            const saved = await save.mutateAsync({ action, request });
            void message.success(t(target.mode === "renew" ? "document.renewed" : "document.saved", saved.typeName));
            onClose();
        } catch (error) {
            setErrors(error instanceof ApiError && error.code === "stale_data" ? [t("common.stale")]
                : applyServerErrors(error, form.setError, FIELDS));
        }
    });

    const deleteCurrent = () => {
        if (!doc) {
            return;
        }
        modal.confirm({
            title: t("document.delete.title"),
            content: t(doc.replacesId ? "document.delete.textRestore" : "document.delete.text"),
            okText: t("common.delete"),
            okButtonProps: { danger: true },
            cancelText: t("common.cancel"),
            onOk: async () => {
                try {
                    await remove.mutateAsync({ id: doc.id, version: doc.version });
                    void message.success(t("document.deleted", doc.typeName));
                    onClose();
                } catch (error) {
                    void message.error(error instanceof ApiError && error.fieldErrors[0]
                        ? t(error.fieldErrors[0].messageKey, ...error.fieldErrors[0].args) : errorMessage(error));
                }
            },
        });
    };

    const upload = async (file: File) => {
        if (!doc) {
            return;
        }
        if (file.size > MAX_FILE_BYTES) {
            void message.error(t("file.tooLarge", file.name, 10));
            return;
        }
        try {
            const updated = await attach.mutateAsync({ documentId: doc.id, file });
            if (target && target.mode === "edit") {
                onChange({ ...target, document: updated });
            }
            void message.success(t("document.files.added", file.name));
        } catch (error) {
            void message.error(error instanceof ApiError && error.fieldErrors[0]
                ? t(error.fieldErrors[0].messageKey, ...error.fieldErrors[0].args) : errorMessage(error));
        }
    };

    const removeFile = async (fileId: number, name: string) => {
        try {
            const updated = await detach.mutateAsync(fileId);
            if (target && target.mode === "edit") {
                onChange({ ...target, document: updated });
            }
            void message.success(t("document.files.removed", name));
        } catch (error) {
            void message.error(errorMessage(error));
        }
    };

    const title = !target ? "" : target.mode === "renew" ? t("document.renew.title", target.row.typeName)
        : target.mode === "edit" ? t("document.edit", `${target.row.typeName} — ${target.row.ownerLabel}`)
            : target.row ? t("document.add", `${target.row.typeName} — ${target.row.ownerLabel}`) : t("document.create");

    const showFiles = target?.mode === "edit" && doc !== null;

    return (
        <FormDrawer
            title={title}
            open={open}
            onClose={onClose}
            onSubmit={() => void submit()}
            saving={save.isPending}
            errors={errors}
            readOnly={!editable}
            width={600}
            actions={target?.mode === "edit" && editable && (
                <>
                    <Button icon={<RedoOutlined />} onClick={() => onChange({ mode: "renew", row: target.row, document: target.document })}>
                        {t("document.renew")}
                    </Button>
                    <Button danger icon={<DeleteOutlined />} onClick={deleteCurrent}>{t("common.delete")}</Button>
                </>
            )}
        >
            {target?.mode === "renew" && (
                <Alert type="info" showIcon style={{ marginBottom: 16 }}
                       title={t("document.renew.hint", target.document.expiresOn ? formatDate(target.document.expiresOn) : t("document.noExpiry"))} />
            )}
            <Row gutter={16}>
                <Col span={8}>
                    <Field control={control} name="subject" label={t("document.subject")} required>
                        {(f) => (
                            <Select id="subject" value={f.value} disabled={fixedOwner}
                                    onChange={(v) => { f.onChange(v); form.setValue("ownerId", null); form.setValue("typeId", null); }}
                                    options={(["VEHICLE", "DRIVER"] as const).map((s) => ({ value: s, label: t(`enum.DocumentSubject.${s}`) }))} />
                        )}
                    </Field>
                </Col>
                <Col span={16}>
                    <Field control={control} name="ownerId" label={t("document.owner")} required>
                        {(f) => (
                            <Select id="ownerId" showSearch={{optionFilterProp: "label"}} value={f.value ?? undefined} disabled={fixedOwner}
                                    onChange={(v: number) => f.onChange(v)}
                                    options={fixedOwner && target?.row ? [{ value: target.row.ownerId, label: target.row.ownerLabel }] : ownerOptions} />
                        )}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="typeId" label={t("document.type")} required>
                        {(f) => (
                            <Select id="typeId" value={f.value ?? undefined} disabled={fixedOwner} onChange={(v: number) => f.onChange(v)}
                                    options={fixedOwner && target?.row ? [{ value: target.row.typeId, label: target.row.typeName }] : typeOptions} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="number" label={t("document.number")}>
                        {(f) => <Input {...f} id="number" maxLength={60} autoFocus />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="issuer" label={t("document.issuer")}>
                        {(f) => <Input {...f} id="issuer" maxLength={80} />}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="issuedOn" label={t("document.issuedOn")}>
                        {(f) => (
                            <DatePicker id="issuedOn" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")} disabledDate={(d) => d.isAfter(dayjs(), "day")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={12}>
                    <Field control={control} name="expiresOn" label={t("document.expiresOn")} help={t("document.expiresOn.help")}>
                        {(f) => (
                            <DatePicker id="expiresOn" value={f.value ?? null} onChange={(d) => f.onChange(d)} format={DATE_FORMAT}
                                        placeholder={t("common.datePrompt")} style={{ width: "100%" }} />
                        )}
                    </Field>
                </Col>
                <Col span={24}>
                    <Field control={control} name="notes" label={t("document.notes")}>
                        {(f) => <Input.TextArea {...f} id="notes" rows={2} maxLength={500} showCount />}
                    </Field>
                </Col>
            </Row>

            {showFiles && doc && (
                <>
                    <div className="fms-form-section">{t("document.files")}</div>
                    {doc.files.length === 0 && <Typography.Text type="secondary">{t("document.files.none")}</Typography.Text>}
                    {doc.files.map((file) => (
                        <div key={file.id} className="fms-file-row">
                            <FileOutlined />
                            <div className="fms-file-name">
                                <Typography.Text strong>{file.name}</Typography.Text>
                                <Typography.Text type="secondary">{sizeLabel(file.size)} · {formatDate(file.addedAt)}</Typography.Text>
                            </div>
                            <Button type="link" size="small" onClick={() => void openFile(file.id, file.name)}>{t("document.files.open")}</Button>
                            {editable && (
                                <Popconfirm title={t("document.files.remove.title")} description={t("document.files.remove.message", file.name)}
                                            okText={t("document.files.remove")} okButtonProps={{ danger: true }} cancelText={t("common.cancel")}
                                            onConfirm={() => void removeFile(file.id, file.name)}>
                                    <Button type="link" size="small" danger>{t("document.files.remove")}</Button>
                                </Popconfirm>
                            )}
                        </div>
                    ))}
                    {editable && (
                        <Upload accept={ACCEPTED_FILES} multiple showUploadList={false}
                                beforeUpload={(file) => { void upload(file); return false; }}>
                            <Button icon={<PaperClipOutlined />} loading={attach.isPending} style={{ marginTop: 8 }}>{t("document.files.add")}</Button>
                        </Upload>
                    )}
                    <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>{t("document.files.saasHelp")}</Typography.Paragraph>

                    <div className="fms-form-section">{t("document.history")}</div>
                    {!history.isPending && (history.data ?? []).filter((h) => !h.current).length === 0 && (
                        <Typography.Text type="secondary">{t("document.history.none")}</Typography.Text>
                    )}
                    {(history.data ?? []).filter((h) => !h.current).map((h) => (
                        <div key={h.id} className="fms-file-row">
                            <div className="fms-file-name">
                                <Typography.Text strong>{h.number ?? t("common.none")} <Tag>{t("document.previous")}</Tag></Typography.Text>
                                <Typography.Text type="secondary">
                                    {t("document.expiresOn")} : {h.expiresOn ? formatDate(h.expiresOn) : t("document.noExpiry")}
                                    {h.files.length ? ` · ${t("document.files.count", h.files.length)}` : ""}
                                </Typography.Text>
                            </div>
                            {h.files.map((f) => (
                                <Button key={f.id} type="link" size="small" onClick={() => void openFile(f.id, f.name)}>{f.name}</Button>
                            ))}
                        </div>
                    ))}
                </>
            )}
        </FormDrawer>
    );
}
