import { useEffect, useRef, useState, type RefObject } from "react";
import { Checkbox, Form, Input, Radio, Select, Tag } from "antd";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { ActiveTag, ReferenceList } from "../ReferenceList";
import { TRANSACTION_NATURES, type TransactionCategoryItem, type TransactionDirection, type TransactionNature } from "../api";
import { Field } from "@/components/Field";
import { CoverSelect, useEnvelopes } from "../../funds/CoverSelect";
import { useCoverCategory } from "../../funds/api";
import { t } from "@/i18n/t";

const required = t("validation.required");
const DIRECTIONS: TransactionDirection[] = ["INFLOW", "OUTFLOW"];
/** "Internal transfer" is reserved to the system transfer categories. */
const USER_NATURES = TRANSACTION_NATURES.filter((n) => n !== "TRANSFER");

const schema = z.object({
    name: z.string().refine((v) => v.trim().length > 0, required),
    direction: z.enum(DIRECTIONS).nullable().refine((v) => v !== null, required),
    nature: z.enum(TRANSACTION_NATURES).nullable().refine((v) => v !== null, required),
    directEntry: z.boolean(),
    requiresVehicle: z.boolean(),
    active: z.boolean(),
});
type Values = z.input<typeof schema>;

/** Settings › Collections and finances › Transaction categories (desktop CategoriesScreen). */
export function TransactionCategoriesSection() {
    const [direction, setDirection] = useState<TransactionDirection | "ALL">("ALL");
    // GL (envelopes, Standard): read by the owner and the accountant; system categories included, changed from the table
    // (without opening the drawer) or from the drawer
    const { reader, feature } = useEnvelopes();
    const cover = useCoverCategory();
    const newGl = useRef(0);
    const hasGl = (c: Pick<TransactionCategoryItem, "direction" | "nature">) =>
        c.direction === "OUTFLOW" && c.nature !== "TRANSFER";
    return (
        <ReferenceList<TransactionCategoryItem, Values>
            section="TRANSACTION_CATEGORIES"
            titleKey="settings.txCategories"
            endpoint="/api/transaction-categories"
            createLabelKey="txCategory.create"
            editTitle={(c) => t("txCategory.edit", c.name)}
            createdKey="txCategory.created"
            updatedKey="txCategory.updated"
            labelOf={(c) => c.name}
            deletable
            lockedReason={(c) => (c.system ? t(reader && hasGl(c) ? "txCategory.system.glHelp" : "txCategory.system.help") : null)}
            filter={(c) => direction === "ALL" || c.direction === direction}
            header={
                <Radio.Group value={direction} onChange={(e) => setDirection(e.target.value)} optionType="button"
                             style={{ marginBottom: 12 }}
                             options={[{ value: "ALL", label: t("common.all") },
                                 ...DIRECTIONS.map((d) => ({ value: d, label: t(`enum.TransactionDirection.${d}`) }))]} />
            }
            columns={[
                { title: t("txCategory.name"), dataIndex: "name" },
                { title: t("txCategory.direction"), dataIndex: "direction", width: 100,
                    render: (d: TransactionDirection) => <Tag color={d === "INFLOW" ? "green" : "volcano"}>{t(`enum.TransactionDirection.${d}`)}</Tag> },
                { title: t("txCategory.nature"), dataIndex: "nature", width: 220,
                    render: (n: TransactionNature) => t(`enum.TransactionNature.${n}`) },
                { title: t("txCategory.kind"), dataIndex: "system", width: 120,
                    render: (s: boolean) => (s ? <Tag>{t("txCategory.system")}</Tag> : t("txCategory.custom")) },
                { title: t("common.status"), dataIndex: "active", width: 110, render: (a: boolean) => <ActiveTag active={a} /> },
                ...(reader ? [{ title: t("txCategory.gl"), key: "cover", width: 130,
                    render: (_: unknown, c: TransactionCategoryItem) => (hasGl(c) ? <CoverSelect categoryId={c.id} /> : null) }] : []),
            ]}
            resolver={zodResolver(schema)}
            emptyValues={() => ({ name: "", direction: direction === "ALL" ? "OUTFLOW" : direction, nature: "OPERATING",
                directEntry: true, requiresVehicle: false, active: true })}
            toValues={(c) => ({ name: c.name, direction: c.direction, nature: c.nature, directEntry: c.directEntry,
                requiresVehicle: c.requiresVehicle, active: c.active })}
            toBody={(v) => v}
            drawerExtra={(item) => (reader && (item === null || hasGl(item)) ? (
                <Form layout="vertical">
                    <Form.Item label={t("txCategory.gl")} help={t(item === null ? "txCategory.gl.createHelp" : "txCategory.gl.help")}>
                        {item === null ? <NewCategoryGl chosen={newGl} />
                            : <CoverSelect categoryId={item.id} block />}
                    </Form.Item>
                </Form>
            ) : null)}
            afterSave={async (saved, _values) => {
                // GL chosen while creating: applied once the category exists (outflows only)
                const chosen = newGl.current;
                if (chosen !== 0 && feature.entitled && hasGl(saved)) {
                    await cover.mutateAsync({ categoryId: saved.id, fundId: chosen });
                }
            }}
            fields={["name", "direction", "nature", "directEntry", "requiresVehicle", "active"]}
            renderForm={({ control }, { item }) => {
                const flowLocked = item?.used ?? false;
                return (
                    <>
                        <Field control={control} name="name" label={t("txCategory.name")} required>
                            {(f) => <Input {...f} id="name" maxLength={60} autoFocus />}
                        </Field>
                        <Field control={control} name="direction" label={t("txCategory.direction")} required
                               help={flowLocked ? t("txCategory.flowLocked.help") : undefined}>
                            {(f) => (
                                <Radio.Group value={f.value} onChange={(e) => f.onChange(e.target.value)} disabled={flowLocked}
                                             options={DIRECTIONS.map((d) => ({ value: d, label: t(`enum.TransactionDirection.${d}`) }))} />
                            )}
                        </Field>
                        <Field control={control} name="nature" label={t("txCategory.nature")} help={t("txCategory.nature.help")} required>
                            {(f) => (
                                <Select id="nature" value={f.value ?? undefined} onChange={f.onChange} disabled={flowLocked}
                                        options={(item?.system ? TRANSACTION_NATURES : USER_NATURES)
                                            .map((n) => ({ value: n, label: t(`enum.TransactionNature.${n}`) }))} />
                            )}
                        </Field>
                        <Field control={control} name="directEntry" help={t("txCategory.directEntry.help")}>
                            {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("txCategory.directEntry")}</Checkbox>}
                        </Field>
                        <Field control={control} name="requiresVehicle">
                            {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("txCategory.requiresVehicle")}</Checkbox>}
                        </Field>
                        <Field control={control} name="active">
                            {(f) => <Checkbox checked={f.value} onChange={(e) => f.onChange(e.target.checked)}>{t("reference.active")}</Checkbox>}
                        </Field>
                    </>
                );
            }}
        />
    );
}

/** GL of a category being created: starts at the owner's each time the drawer opens, applied after the creation. */
function NewCategoryGl({ chosen }: { chosen: RefObject<number> }) {
    const [value, setValue] = useState(0);
    useEffect(() => {
        chosen.current = 0;
    }, [chosen]);
    return <CoverSelect categoryId={null} block value={value} onChange={(v) => { chosen.current = v; setValue(v); }} />;
}
