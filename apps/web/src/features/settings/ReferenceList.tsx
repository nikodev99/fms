import { useEffect, useState, type ReactNode } from "react";
import { Alert, App, Button, Drawer, Empty, Form, Popconfirm, Space, Table, Tag, Typography, type TableColumnsType } from "antd";
import { DeleteOutlined, LockOutlined, PlusOutlined } from "@ant-design/icons";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm, type DefaultValues, type FieldValues, type Resolver, type UseFormReturn } from "react-hook-form";
import { settingsKeys, type SettingsSection } from "./api";
import { ReadOnlyNotice, useSectionAccess } from "./access";
import { api, ApiError, post, put } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { invalidateFleet } from "@/lib/fleetQueries";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

interface Item {
    id: number;
    version: number;
}

export interface ReferenceListProps<T extends Item, V extends FieldValues> {
    section: SettingsSection;
    titleKey: string;
    descriptionKey?: string;
    /** REST resource, e.g. "/api/document-types". */
    endpoint: string;
    columns: TableColumnsType<T>;
    createLabelKey: string;
    editTitle: (item: T) => string;
    createdKey: string;
    updatedKey: string;
    /** Name shown in the success message. */
    labelOf: (item: T) => string;
    resolver?: Resolver<V>;
    emptyValues: () => V;
    toValues: (item: T) => V;
    /** POST/PUT body without the version (added here). */
    toBody: (values: V) => object;
    fields: readonly string[];
    /** The drawer's fields. */
    renderForm: (form: UseFormReturn<V>, ctx: { item: T | null; disabled: boolean }) => ReactNode;
    /** Offer "Delete" (only lists the desktop lets users delete). */
    deletable?: boolean;
    /** Item that cannot be changed at all (system category): the reason, shown instead of the form. */
    lockedReason?: (item: T) => string | null;
    /** Rows shown (default: all). */
    filter?: (item: T) => boolean;
    /** Content above the table (warnings...). */
    header?: ReactNode;
    /** Called after a create/update/delete (e.g. other queries to refresh). */
    onChanged?: () => void;
    /**
     * Second request after a create/update, with what was saved (e.g. the categories a provision covers, kept by the
     * envelopes). Its error is shown in the drawer, the item itself being saved.
     */
    afterSave?: (saved: T, values: V) => Promise<void>;
    /**
     * Content of the drawer below the form, outside its locked state (e.g. the GL of a system category, saved on its
     * own). {@code item} null: creation.
     */
    drawerExtra?: (item: T | null) => ReactNode;
}

type Editing<T> = { mode: "closed" } | { mode: "create" } | { mode: "edit"; item: T };

/**
 * Generic reference list of Settings (the SaaS twin of the desktop CrudScreen): table, drawer form, create, update
 * with the loaded version, optional delete (refused by the server while the item is used). Read-only for a role or a
 * subscription that cannot change the section.
 */
export function ReferenceList<T extends Item, V extends FieldValues>(p: ReferenceListProps<T, V>) {
    const { message } = App.useApp();
    const client = useQueryClient();
    const { editable } = useSectionAccess(p.section);
    const [editing, setEditing] = useState<Editing<T>>({ mode: "closed" });
    const [globalErrors, setGlobalErrors] = useState<string[]>([]);
    const list = useQuery({ queryKey: settingsKeys.list(p.endpoint), queryFn: () => api<T[]>(p.endpoint) });
    const form = useForm<V>({ resolver: p.resolver });

    const item = editing.mode === "edit" ? editing.item : null;
    const locked = item && p.lockedReason ? p.lockedReason(item) : null;
    const disabled = !editable || locked !== null;

    useEffect(() => {
        if (editing.mode !== "closed") {
            form.reset((item ? p.toValues(item) : p.emptyValues()) as DefaultValues<V>);
            setGlobalErrors([]);
        }
    }, [editing]);

    const refresh = async () => {
        await client.invalidateQueries({ queryKey: settingsKeys.list(p.endpoint) });
        // mandatory document types, maintenance types…: alerts and fleet screens read them
        await invalidateFleet(client);
        p.onChanged?.();
    };

    const save = useMutation({
        mutationFn: (values: V) =>
            item
                ? put<T>(`${p.endpoint}/${item.id}`, { ...p.toBody(values), version: item.version })
                : post<T>(p.endpoint, p.toBody(values)),
        onSuccess: refresh,
    });

    const remove = useMutation({
        mutationFn: (target: T) => api<void>(`${p.endpoint}/${target.id}?version=${target.version}`, { method: "DELETE" }),
        onSuccess: refresh,
    });

    const submit = form.handleSubmit(async (values) => {
        setGlobalErrors([]);
        try {
            const saved = await save.mutateAsync(values);
            if (p.afterSave) {
                await p.afterSave(saved, values);
            }
            void message.success(t(item ? p.updatedKey : p.createdKey, p.labelOf(saved)));
            setEditing({ mode: "closed" });
        } catch (error) {
            if (error instanceof ApiError && error.code === "stale_data") {
                setGlobalErrors([t("error.stale_data")]);
                await refresh();
            } else {
                setGlobalErrors(applyServerErrors(error, form.setError, p.fields));
            }
        }
    });

    const onDelete = async (target: T) => {
        try {
            await remove.mutateAsync(target);
            void message.success(t("reference.deleted"));
            setEditing({ mode: "closed" });
        } catch (error) {
            setGlobalErrors(applyServerErrors(error, form.setError, []));
        }
    };

    const columns: TableColumnsType<T> = p.lockedReason
        ? [
            ...p.columns,
            {
                key: "lock",
                width: 40,
                render: (_, row) => (p.lockedReason?.(row) ? <LockOutlined title={p.lockedReason(row) ?? ""} /> : null),
            },
        ]
        : p.columns;

    const rows = (list.data ?? []).filter(p.filter ?? (() => true));

    return (
        <section className="fms-settings-section">
            <div className="fms-toolbar">
                <div>
                    <Typography.Title level={4} style={{ margin: 0 }}>{t(p.titleKey)}</Typography.Title>
                    {p.descriptionKey && <Typography.Text type="secondary">{t(p.descriptionKey)}</Typography.Text>}
                </div>
                {editable && (
                    <Button type="primary" icon={<PlusOutlined />} onClick={() => setEditing({ mode: "create" })}>
                        {t(p.createLabelKey)}
                    </Button>
                )}
            </div>
            <ReadOnlyNotice section={p.section} />
            {p.header}
            {list.isError ? (
                <Alert type="error" showIcon title={errorMessage(list.error)}
                       action={<Button onClick={() => void list.refetch()}>{t("common.retry")}</Button>} />
            ) : (
                <Table<T>
                    rowKey="id"
                    size="middle"
                    columns={columns}
                    dataSource={rows}
                    loading={list.isPending}
                    pagination={{ pageSize: 50, hideOnSinglePage: true }}
                    scroll={{ x: 640 }}
                    onRow={(row) => ({ onClick: () => setEditing({ mode: "edit", item: row }), style: { cursor: "pointer" } })}
                    locale={{ emptyText: <Empty description={t("common.none")} /> }}
                />
            )}

            <Drawer
                title={item ? p.editTitle(item) : t(p.createLabelKey)}
                open={editing.mode !== "closed"}
                onClose={() => setEditing({ mode: "closed" })}
                size={520}
                destroyOnHidden
                footer={
                    <Space style={{ display: "flex", justifyContent: "space-between", width: "100%" }}>
            <span>
              {item && p.deletable && !disabled && (
                  <Popconfirm
                      title={t("reference.delete.title")}
                      description={t("reference.delete.message")}
                      okText={t("common.delete")}
                      cancelText={t("common.cancel")}
                      okButtonProps={{ danger: true }}
                      onConfirm={() => void onDelete(item)}
                  >
                      <Button danger icon={<DeleteOutlined />} loading={remove.isPending}>{t("common.delete")}</Button>
                  </Popconfirm>
              )}
            </span>
                        <Space>
                            <Button onClick={() => setEditing({ mode: "closed" })}>{disabled ? t("common.close") : t("common.cancel")}</Button>
                            {!disabled && (
                                <Button type="primary" loading={save.isPending} onClick={() => void submit()}>{t("common.save")}</Button>
                            )}
                        </Space>
                    </Space>
                }
            >
                {locked && <Alert type="info" showIcon icon={<LockOutlined />} style={{ marginBottom: 16 }} title={locked} />}
                {!editable && !locked && <ReadOnlyNotice section={p.section} />}
                {globalErrors.length > 0 && <Alert type="error" showIcon style={{ marginBottom: 16 }} title={globalErrors.join(" ")} />}
                <Form layout="vertical" disabled={disabled} onFinish={() => void submit()} requiredMark>
                    {p.renderForm(form, { item, disabled })}
                    <button type="submit" hidden />
                </Form>
                {editing.mode !== "closed" && p.drawerExtra?.(item)}
            </Drawer>
        </section>
    );
}

/** "Active" / "Inactive" tag for the lists. */
export function ActiveTag({ active }: { active: boolean }) {
    return active ? <Tag color="green">{t("common.active")}</Tag> : <Tag>{t("common.inactive")}</Tag>;
}
