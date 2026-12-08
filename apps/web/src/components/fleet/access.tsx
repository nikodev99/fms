import { Alert } from "antd";
import { useSettingsAccess, type ModuleArea } from "@/features/settings/api.ts";
import { errorMessage } from "@/lib/errors.ts";
import { t } from "@/i18n/t.ts";

/**
 * What the member may change in a module (server ModuleArea): the fleet (owner, fleet manager), the cash desk (owner,
 * cashier), the treasury (owner, cashier, accountant), its control (owner). The others read. The server refuses anyway;
 * this greys out what it would refuse.
 */
export function useModuleAccess(area: ModuleArea = "FLEET") {
    const access = useSettingsAccess();
    const entry = access.data?.modules?.[area];
    return {
        loading: access.isPending,
        error: access.isError ? access.error : null,
        editable: entry?.editable ?? false,
        reason: entry?.reason ?? null,
    };
}

/** Banner of a module the member can only read (role, or read-only subscription). */
export function ModuleReadOnlyNotice({ area = "FLEET" }: { area?: ModuleArea }) {
    const { loading, error, editable, reason } = useModuleAccess(area);
    if (error) {
        return <Alert type="error" showIcon style={{ marginBottom: 16 }} title={t("settings.access.error", errorMessage(error))} />;
    }
    if (loading || editable) {
        return null;
    }
    return (
        <Alert
            type="info"
            showIcon
            style={{ marginBottom: 16 }}
            title={reason === "SUBSCRIPTION" ? t("settings.readOnly.subscription") : t(`module.readOnly.role.${area}`)}
        />
    );
}