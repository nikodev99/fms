import { useEffect, useState, type ReactNode } from "react";
import { Alert, App, Button, Form, Skeleton, Typography } from "antd";
import { useForm, type DefaultValues, type FieldValues, type Resolver, type UseFormReturn } from "react-hook-form";
import { useSaveSettingsForm, useSettingsForm, type FormName, type SettingsSection } from "./api";
import { ReadOnlyNotice, useSectionAccess } from "./access";
import { ApiError } from "@/lib/api";
import { applyServerErrors } from "@/lib/forms";
import { errorMessage } from "@/lib/errors";
import { t } from "@/i18n/t";

interface Options<F extends { version: number }, V extends FieldValues> {
    name: FormName;
    section: SettingsSection;
    /** Client checks (comfort only: the domain rules run on the server). */
    resolver?: Resolver<V>;
    toValues: (form: F) => V;
    /** PUT body; must carry the loaded version (409 stale_data otherwise). */
    toBody: (values: V, loaded: F) => unknown;
    /** Field names of the form, for the server's field errors. */
    fields: readonly string[];
    savedKey: string;
    /** After a successful save (e.g. refresh what depends on these settings). */
    onSaved?: () => void;
}

/**
 * One settings form stored on the server as simple keys: load, edit with React Hook Form, save with the loaded version,
 * server refusals under their fields. The form is disabled when the role or the subscription does not allow changes.
 */
export function useSettingsSection<F extends { version: number }, V extends FieldValues>(o: Options<F, V>) {
    const { message } = App.useApp();
    const query = useSettingsForm<F>(o.name);
    const save = useSaveSettingsForm<F>(o.name);
    const { editable } = useSectionAccess(o.section);
    const [globalErrors, setGlobalErrors] = useState<string[]>([]);
    const [stale, setStale] = useState(false);
    const form = useForm<V>({ resolver: o.resolver, mode: "onSubmit" });

    useEffect(() => {
        if (query.data) {
            form.reset(o.toValues(query.data) as DefaultValues<V>);
        }
    }, [query.data]);

    const submit = form.handleSubmit(async (values) => {
        if (!query.data) {
            return;
        }
        setGlobalErrors([]);
        setStale(false);
        try {
            await save.mutateAsync(o.toBody(values, query.data));
            void message.success(t(o.savedKey));
            o.onSaved?.();
        } catch (error) {
            if (error instanceof ApiError && error.code === "stale_data") {
                setStale(true);
            } else {
                setGlobalErrors(applyServerErrors(error, form.setError, o.fields));
            }
        }
    });

    const reload = async () => {
        setStale(false);
        setGlobalErrors([]);
        const fresh = await query.refetch();
        if (fresh.data) {
            form.reset(o.toValues(fresh.data) as DefaultValues<V>);
        }
    };

    return { form, query, loaded: query.data, disabled: !editable, submit, saving: save.isPending, globalErrors, stale, reload };
}

interface CardProps<V extends FieldValues> {
    titleKey: string;
    descriptionKey?: string;
    section: SettingsSection;
    state: {
        form: UseFormReturn<V>;
        query: { isPending: boolean; isError: boolean; error: unknown };
        disabled: boolean;
        submit: () => Promise<void>;
        saving: boolean;
        globalErrors: string[];
        stale: boolean;
        reload: () => Promise<void>;
    };
    children: ReactNode;
}

/** Layout of a settings form: title, description, notices, fields, save button. */
export function SettingsCard<V extends FieldValues>({ titleKey, descriptionKey, section, state, children }: CardProps<V>) {
    if (state.query.isPending) {
        return <Skeleton active />;
    }
    if (state.query.isError) {
        return <Alert type="error" showIcon title={errorMessage(state.query.error)} />;
    }
    return (
        <section className="fms-settings-section">
            <Typography.Title level={4} style={{ marginTop: 0 }}>{t(titleKey)}</Typography.Title>
            {descriptionKey && <Typography.Paragraph type="secondary">{t(descriptionKey)}</Typography.Paragraph>}
            <ReadOnlyNotice section={section} />
            {state.stale && (
                <Alert
                    type="warning"
                    showIcon
                    style={{ marginBottom: 16 }}
                    title={t("settings.stale")}
                    action={<Button size="small" onClick={() => void state.reload()}>{t("settings.reload")}</Button>}
                />
            )}
            {state.globalErrors.length > 0 && (
                <Alert type="error" showIcon style={{ marginBottom: 16 }} title={state.globalErrors.join(" ")} />
            )}
            <Form layout="vertical" disabled={state.disabled} onFinish={() => void state.submit()} requiredMark>
                {children}
                {!state.disabled && (
                    <Button type="primary" htmlType="submit" loading={state.saving} disabled={!state.form.formState.isDirty}>
                        {t("common.save")}
                    </Button>
                )}
            </Form>
        </section>
    );
}
