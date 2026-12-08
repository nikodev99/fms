import type { ReactNode } from "react";
import { Alert, Button, Drawer, Form, Space } from "antd";
import { t } from "@/i18n/t.ts";

interface Props {
    title: ReactNode;
    open: boolean;
    onClose: () => void;
    onSubmit: () => void;
    saving: boolean;
    /** Errors that belong to no field (shown above the form). */
    errors: string[];
    /** Read-only (role, subscription, frozen record): the form is shown disabled and there is no "Save". */
    readOnly?: boolean;
    /** Buttons on the left of the footer (cancel an intervention, delete a document...). */
    actions?: ReactNode;
    width?: number;
    /** Shown under the form, outside it (not disabled with it): e.g. the payments of an intervention. */
    after?: ReactNode;
    children: ReactNode;
}

/** Drawer of a form of the fleet modules: same layout, footer and error banner everywhere. */
export function FormDrawer({ title, open, onClose, onSubmit, saving, errors, readOnly, actions, width = 560, after, children }: Props) {
    return (
        <Drawer
            title={title}
            open={open}
            onClose={onClose}
            size={width}
            destroyOnHidden
            footer={
                <div style={{ display: "flex", justifyContent: "space-between", gap: 8 }}>
                    <Space>{actions}</Space>
                    <Space>
                        <Button onClick={onClose}>{readOnly ? t("common.close") : t("common.cancel")}</Button>
                        {!readOnly && (
                            <Button type="primary" loading={saving} onClick={onSubmit}>
                                {t("common.save")}
                            </Button>
                        )}
                    </Space>
                </div>
            }
        >
            {errors.length > 0 && <Alert type="error" showIcon style={{ marginBottom: 16 }} title={errors.join(" ")} />}
            <Form layout="vertical" disabled={readOnly} onFinish={onSubmit} requiredMark>
                {children}
                <button type="submit" hidden />
            </Form>
            {after}
        </Drawer>
    );
}