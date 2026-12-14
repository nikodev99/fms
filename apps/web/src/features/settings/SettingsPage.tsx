import type { ReactNode } from "react";
import { Alert, Grid, Menu, Select } from "antd";
import {
    AppstoreOutlined,
    AuditOutlined, BankOutlined, BellOutlined, CalculatorOutlined, CalendarOutlined, CarOutlined, CreditCardOutlined,
    FileTextOutlined, FundOutlined, GlobalOutlined, PercentageOutlined, SafetyCertificateOutlined, SwapOutlined,
    ToolOutlined, WarningOutlined,
} from "@ant-design/icons";
import { useNavigate, useSearch } from "@tanstack/react-router";
import { SecurityTab } from "./SecurityTab";
import { SubscriptionTab } from "./SubscriptionTab";
import { NotificationSettings } from "../alerts/NotificationSettings";
import { OperationsSection } from "./sections/OperationsSection";
import { CompanySection } from "./sections/CompanySection";
import { RegionalSection } from "./sections/RegionalSection";
import { DocumentTypesSection, MaintenanceTypesSection, VehicleCategoriesSection } from "./sections/FleetLists";
import { FleetDefaultsSection } from "./sections/FleetDefaultsSection";
import { CollectionPolicySection } from "./sections/CollectionPolicySection";
import { TransactionCategoriesSection } from "./sections/TransactionCategoriesSection";
import { ContributionsSection } from "./sections/ContributionsSection";
import { ItsSection } from "./sections/ItsSection";
import { RecoveriesSection } from "./sections/RecoveriesSection";
import { ProvisionsSection } from "./sections/ProvisionsSection";
import { EnvelopesPolicySection } from "./sections/EnvelopesPolicySection";
import { CompanyTaxesSection } from "./sections/CompanyTaxesSection";
import { useSession } from "@/lib/session";
import { t } from "@/i18n/t";

/** Sections of Settings, same groups and order as the desktop SettingsScreen, plus the online account. */
export const SETTINGS_TABS = [
    "operations", "company", "regional",
    "vehicle-categories", "document-types", "maintenance-types", "fleet-defaults",
    "collection-policy", "transaction-categories",
    "contributions", "its", "recoveries", "company-taxes", "provisions",
    "security", "notifications", "subscription",
] as const;
export type SettingsTab = (typeof SETTINGS_TABS)[number];

interface Entry {
    key: SettingsTab;
    labelKey: string;
    icon: ReactNode;
    render: () => ReactNode;
}

interface Group {
    labelKey: string;
    entries: Entry[];
}

function SubscriptionEntry() {
    const { me } = useSession();
    return me?.role === "OWNER" ? <SubscriptionTab /> : <Alert type="info" showIcon title={t("settings.subscription.ownerOnly")} />;
}

const GROUPS: Group[] = [
    { labelKey: "settings.group.general", entries: [
            { key: "operations", labelKey: "settings.operations", icon: <CalendarOutlined />, render: () => <OperationsSection /> },
            { key: "company", labelKey: "settings.company", icon: <BankOutlined />, render: () => <CompanySection /> },
            { key: "regional", labelKey: "settings.regional", icon: <GlobalOutlined />, render: () => <RegionalSection /> },
        ] },
    { labelKey: "settings.group.fleet", entries: [
            { key: "vehicle-categories", labelKey: "settings.categories", icon: <CarOutlined />, render: () => <VehicleCategoriesSection /> },
            { key: "document-types", labelKey: "settings.documentTypes", icon: <FileTextOutlined />, render: () => <DocumentTypesSection /> },
            { key: "maintenance-types", labelKey: "settings.maintenanceTypes", icon: <ToolOutlined />, render: () => <MaintenanceTypesSection /> },
            { key: "fleet-defaults", labelKey: "settings.fleetDefaults", icon: <WarningOutlined />, render: () => <FleetDefaultsSection /> },
        ] },
    { labelKey: "settings.group.finance", entries: [
            { key: "collection-policy", labelKey: "settings.collectionPolicy", icon: <FundOutlined />, render: () => <CollectionPolicySection /> },
            { key: "transaction-categories", labelKey: "settings.txCategories", icon: <SwapOutlined />, render: () => <TransactionCategoriesSection /> },
        ] },
    { labelKey: "settings.group.payroll", entries: [
            { key: "contributions", labelKey: "settings.contributions", icon: <PercentageOutlined />, render: () => <ContributionsSection /> },
            { key: "its", labelKey: "settings.its", icon: <CalculatorOutlined />, render: () => <ItsSection /> },
            { key: "recoveries", labelKey: "settings.recoveries", icon: <CreditCardOutlined />, render: () => <RecoveriesSection /> },
            { key: "company-taxes", labelKey: "settings.companyTaxes", icon: <AuditOutlined />, render: () => <CompanyTaxesSection /> },
            { key: "provisions", labelKey: "settings.provisions", icon: <AppstoreOutlined />, render: () => (
                    // the provisions table has many columns: the tab takes the whole width of the page
                    <div className="fms-settings-wide"><EnvelopesPolicySection /><ProvisionsSection /></div>
                ) },
        ] },
    { labelKey: "settings.group.account", entries: [
            { key: "security", labelKey: "settings.tab.security", icon: <SafetyCertificateOutlined />, render: () => <SecurityTab /> },
            { key: "notifications", labelKey: "settings.tab.notifications", icon: <BellOutlined />, render: () => <NotificationSettings /> },
            { key: "subscription", labelKey: "settings.tab.subscription", icon: <CreditCardOutlined />, render: () => <SubscriptionEntry /> },
        ] },
];

const ENTRIES = GROUPS.flatMap((g) => g.entries);
const FIRST: Entry = GROUPS[0]!.entries[0]!;

/**
 * Settings: the desktop's sections (General, Fleet, Collections and finances, Payroll and provisions) and the online
 * account (Security, Notifications of this browser, Subscription). Everyone reads every section; the forms are disabled where the role or the
 * subscription does not allow changes, and plan-locked fields show the plan that unlocks them.
 */
export function SettingsPage() {
    const { tab = "operations" } = useSearch({ from: "/app/settings" });
    const navigate = useNavigate();
    const screens = Grid.useBreakpoint();
    const current = ENTRIES.find((e) => e.key === tab) ?? FIRST;
    const open = (key: string) => void navigate({ to: "/settings", search: { tab: key as SettingsTab }, replace: true });

    return (
        <div className="fms-settings">
            {screens.md ? (
                <nav className="fms-panel fms-settings-nav">
                    <Menu
                        mode="inline"
                        selectedKeys={[current.key]}
                        onClick={({ key }) => open(key)}
                        items={GROUPS.map((g) => ({
                            type: "group" as const,
                            key: g.labelKey,
                            label: t(g.labelKey),
                            children: g.entries.map((e) => ({ key: e.key, icon: e.icon, label: t(e.labelKey) })),
                        }))}
                    />
                </nav>
            ) : (
                <Select
                    className="fms-settings-select"
                    value={current.key}
                    onChange={open}
                    options={GROUPS.map((g) => ({
                        label: t(g.labelKey),
                        options: g.entries.map((e) => ({ value: e.key, label: t(e.labelKey) })),
                    }))}
                />
            )}
            <div className="fms-panel fms-settings-content">{current.render()}</div>
        </div>
    );
}
