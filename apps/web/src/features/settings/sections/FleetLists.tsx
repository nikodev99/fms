import { Checkbox, Col, Input, Row, Select, Tag } from "antd";
import { useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ActiveTag, ReferenceList } from "../ReferenceList";
import type { DocumentSubject, DocumentTypeItem, MaintenanceKind, MaintenanceTypeItem, VehicleCategoryItem } from "../api";
import { Field } from "@/components/Field.tsx";
import { IntegerInput } from "@/components/inputs.tsx";
import { formatInteger } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

const required = t("validation.required");
const text = z.string().refine((v) => v.trim().length > 0, required);

// ---------------------------------------------------------------- vehicle categories

const categorySchema = z.object({ name: text, sortOrder: z.number().int().nullable(), active: z.boolean() });
type CategoryValues = z.infer<typeof categorySchema>;

export function VehicleCategoriesSection() {
    const client = useQueryClient();
    return (
        <ReferenceList<VehicleCategoryItem, CategoryValues>
            section="FLEET"
            titleKey="settings.categories"
            endpoint="/api/vehicle-categories"
            createLabelKey="category.create"
            editTitle={(c) => t("category.edit", c.name)}
            createdKey="category.created"
            updatedKey="category.updated"
            labelOf={(c) => c.name}
            deletable
            onChanged={() => void client.invalidateQueries({ queryKey: ["vehicle-categories"] })}
            columns={[
                { title: t("category.name"), dataIndex: "name" },
                { title: t("category.sortOrder"), dataIndex: "sortOrder", width: 100, align: "right" },
                { title: t("common.status"), dataIndex: "active", width: 120, render: (a: boolean) => <ActiveTag active={a} /> },
            ]}
            resolver={zodResolver(categorySchema)}
            emptyValues={() => ({ name: "", sortOrder: 100, active: true })}
            toValues={(c) => ({ name: c.name, sortOrder: c.sortOrder, active: c.active })}
            toBody={(v) => ({ name: v.name, sortOrder: v.sortOrder ?? 0, active: v.active })}
            fields={["name", "sortOrder", "active"]}
            renderForm={({ control }) => (
                <>
                    <Field control={control} name="name" label={t("category.name")} required>
                        {(f) => <Input {...f} id="name" placeholder={t("category.name.prompt")} maxLength={40} autoFocus />}
                    </Field>
                    <Field control={control} name="sortOrder" label={t("category.sortOrder")} help={t("category.sortOrder.help")}>
                        {(f) => <IntegerInput id="sortOrder" value={f.value} onChange={f.onChange} onBlur={f.onBlur} />}
                    </Field>
                    <Field control={control} name="active" help={t("category.active.help")}>
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("category.active")}</Checkbox>}
                    </Field>
                </>
            )}
        />
    );
}

// ---------------------------------------------------------------- document types

const SUBJECTS: DocumentSubject[] = ["VEHICLE", "DRIVER"];
const documentSchema = z.object({
    name: text,
    subject: z.enum(SUBJECTS).nullable().refine((v) => v !== null, required),
    mandatory: z.boolean(),
    active: z.boolean(),
});
type DocumentValues = z.input<typeof documentSchema>;

export function DocumentTypesSection() {
    return (
        <ReferenceList<DocumentTypeItem, DocumentValues>
            section="FLEET"
            titleKey="settings.documentTypes"
            endpoint="/api/document-types"
            createLabelKey="documentType.create"
            editTitle={(d) => t("documentType.edit", d.name)}
            createdKey="documentType.created"
            updatedKey="documentType.updated"
            labelOf={(d) => d.name}
            deletable
            columns={[
                { title: t("documentType.name"), dataIndex: "name" },
                { title: t("documentType.subject"), dataIndex: "subject", width: 140,
                    render: (s: DocumentSubject) => t(`enum.DocumentSubject.${s}`) },
                { title: t("documentType.mandatory"), dataIndex: "mandatory", width: 130,
                    render: (m: boolean) => (m ? <Tag color="blue">{t("common.yes")}</Tag> : t("common.no")) },
                { title: t("common.status"), dataIndex: "active", width: 120, render: (a: boolean) => <ActiveTag active={a} /> },
            ]}
            resolver={zodResolver(documentSchema)}
            emptyValues={() => ({ name: "", subject: "VEHICLE", mandatory: true, active: true })}
            toValues={(d) => ({ name: d.name, subject: d.subject, mandatory: d.mandatory, active: d.active })}
            toBody={(v) => v}
            fields={["name", "subject", "mandatory", "active"]}
            renderForm={({ control }) => (
                <>
                    <Field control={control} name="name" label={t("documentType.name")} required>
                        {(f) => <Input {...f} id="name" maxLength={60} autoFocus />}
                    </Field>
                    <Field control={control} name="subject" label={t("documentType.subject")} required>
                        {(f) => (
                            <Select id="subject" value={f.value ?? undefined} onChange={f.onChange}
                                    options={SUBJECTS.map((s) => ({ value: s, label: t(`enum.DocumentSubject.${s}`) }))} />
                        )}
                    </Field>
                    <Field control={control} name="mandatory" help={t("documentType.mandatory.help")}>
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("documentType.mandatory.check")}</Checkbox>}
                    </Field>
                    <Field control={control} name="active">
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("reference.active")}</Checkbox>}
                    </Field>
                </>
            )}
        />
    );
}

// ---------------------------------------------------------------- maintenance types

const KINDS: MaintenanceKind[] = ["SERVICE", "REPAIR"];
const maintenanceSchema = z.object({
    name: text,
    kind: z.enum(KINDS).nullable().refine((v) => v !== null, required),
    defaultIntervalDays: z.number().int().positive(t("validation.positive")).nullable(),
    defaultIntervalKm: z.number().int().positive(t("validation.positive")).nullable(),
    active: z.boolean(),
});
type MaintenanceValues = z.input<typeof maintenanceSchema>;

export function MaintenanceTypesSection() {
    return (
        <ReferenceList<MaintenanceTypeItem, MaintenanceValues>
            section="FLEET"
            titleKey="settings.maintenanceTypes"
            endpoint="/api/maintenance-types"
            createLabelKey="maintenanceType.create"
            editTitle={(m) => t("maintenanceType.edit", m.name)}
            createdKey="maintenanceType.created"
            updatedKey="maintenanceType.updated"
            labelOf={(m) => m.name}
            deletable
            columns={[
                { title: t("maintenanceType.name"), dataIndex: "name" },
                { title: t("maintenanceType.kind"), dataIndex: "kind", width: 130,
                    render: (k: MaintenanceKind) => <Tag color={k === "REPAIR" ? "orange" : "default"}>{t(`enum.MaintenanceKind.${k}`)}</Tag> },
                { title: t("maintenanceType.interval"), key: "interval", width: 200,
                    render: (_, m) => intervalLabel(m) },
                { title: t("common.status"), dataIndex: "active", width: 120, render: (a: boolean) => <ActiveTag active={a} /> },
            ]}
            resolver={zodResolver(maintenanceSchema)}
            emptyValues={() => ({ name: "", kind: "SERVICE", defaultIntervalDays: null, defaultIntervalKm: null, active: true })}
            toValues={(m) => ({ name: m.name, kind: m.kind, defaultIntervalDays: m.defaultIntervalDays,
                defaultIntervalKm: m.defaultIntervalKm, active: m.active })}
            toBody={(v) => v}
            fields={["name", "kind", "defaultIntervalDays", "defaultIntervalKm", "active"]}
            renderForm={({ control }) => (
                <>
                    <Field control={control} name="name" label={t("maintenanceType.name")} required>
                        {(f) => <Input {...f} id="name" maxLength={60} autoFocus />}
                    </Field>
                    <Field control={control} name="kind" label={t("maintenanceType.kind")} help={t("maintenanceType.kind.help")} required>
                        {(f) => (
                            <Select id="kind" value={f.value ?? undefined} onChange={f.onChange}
                                    options={KINDS.map((k) => ({ value: k, label: t(`enum.MaintenanceKind.${k}`) }))} />
                        )}
                    </Field>
                    <div className="fms-form-section">{t("maintenanceType.section.interval")}</div>
                    <Row gutter={16}>
                        <Col span={12}>
                            <Field control={control} name="defaultIntervalDays" label={t("maintenanceType.intervalDays")}>
                                {(f) => <IntegerInput id="defaultIntervalDays" value={f.value} onChange={f.onChange} min={1} unit={t("unit.days")} />}
                            </Field>
                        </Col>
                        <Col span={12}>
                            <Field control={control} name="defaultIntervalKm" label={t("maintenanceType.intervalKm")}>
                                {(f) => <IntegerInput id="defaultIntervalKm" value={f.value} onChange={f.onChange} min={1} unit={t("unit.km")} />}
                            </Field>
                        </Col>
                    </Row>
                    <p className="fms-help">{t("maintenanceType.interval.help")}</p>
                    <Field control={control} name="active">
                        {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("reference.active")}</Checkbox>}
                    </Field>
                </>
            )}
        />
    );
}

function intervalLabel(m: MaintenanceTypeItem): string {
    const parts: string[] = [];
    if (m.defaultIntervalDays) parts.push(`${formatInteger(m.defaultIntervalDays)} ${t("unit.days")}`);
    if (m.defaultIntervalKm) parts.push(`${formatInteger(m.defaultIntervalKm)} ${t("unit.km")}`);
    return parts.length > 0 ? parts.join(" · ") : t("common.none");
}
