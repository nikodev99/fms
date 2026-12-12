import type { BillingCycle, PlanView } from "./api";
import { formatMoney } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

/**
 * Labels of the entitlement keys of gu-subscription (application.yml). A key without a label is not shown: the
 * catalogue can gain a technical entitlement without a marketing line.
 */
const FEATURE_LABELS: Record<string, string> = {
    mobile_money_payouts: "Paiement des salaires par Mobile Money",
    fund_accounting: "Enveloppes (GL) : Salaires, Taxes et chaque provision remplis par les versements, la part du propriétaire au franc près",
    advanced_loans: "Suivi complet des crédits véhicules, remboursés par leur enveloppe",
    vehicle_profitability: "Rentabilité avancée par véhicule : le vrai bénéfice de chaque véhicule",
    driver_comparison: "Comparaison des chauffeurs : régularité et projection sur la période",
    period_comparison: "Comparaisons mensuelles et annuelles",
    cash_forecast: "Prévision de trésorerie : aurai-je assez d’argent le mois prochain ?",
    batch_salary_payments: "Paiements groupés des salaires",
    advanced_reports: "Rapports détaillés et comparaisons",
    syscohada_export: "Export comptable SYSCOHADA",
    excel_export: "Exports Excel",
    bulk_import: "Import en masse de l’historique",
    scheduled_salary_payments: "Paiements de salaires programmés",
    multi_level_payment_approval: "Validation des paiements à plusieurs niveaux",
    custom_document_templates: "Modèles de documents personnalisés",
    bulk_document_generation: "Génération de documents en masse",
    scheduled_reports: "Rapports programmés",
    api_access: "Accès API",
    webhook_access: "Webhooks",
    multi_branch: "Plusieurs agences",
    advanced_forecasting: "Prévisions financières avancées",
};

const LIMIT_ORDER = ["active_vehicles", "users", "locations", "storage_mb"];

function storage(mb: number): string {
    return mb >= 1024 ? `${new Intl.NumberFormat("fr-FR").format(mb / 1024)} Go` : `${mb} Mo`;
}

export function limitLines(plan: PlanView): string[] {
    return LIMIT_ORDER.filter((key) => key in plan.limits).map((key) => {
        const max = plan.limits[key];
        if (key === "storage_mb") {
            return max === null || max === undefined ? "" : t("plans.limit.storage_mb", storage(max));
        }
        return max === null || max === undefined ? t(`plans.limit.${key}.unlimited`) : t(`plans.limit.${key}`, max);
    }).filter((line) => line !== "");
}

/** Features this plan adds to the one below it (plans inherit: "Tout Standard, plus : …"). */
export function addedFeatures(plan: PlanView, lower: PlanView | undefined): string[] {
    const inherited = new Set(lower?.features ?? []);
    return plan.features.filter((f) => !inherited.has(f)).map((f) => FEATURE_LABELS[f]).filter((l): l is string => !!l);
}

export const ESSENTIALS = [1, 2, 3, 4, 5].map((i) => t(`plans.essentials.${i}`));

export function priceLabel(plan: PlanView, cycle: BillingCycle): string | null {
    const price = plan.prices[cycle];
    return price ? formatMoney(price.amountMinor, price.currency) : null;
}

/** Cycles priced on at least one plan, in calendar order. */
export function pricedCycles(plans: PlanView[]): BillingCycle[] {
    const priced = new Set(plans.flatMap((p) => Object.keys(p.prices) as BillingCycle[]));
    return (["MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL"] as BillingCycle[]).filter((c) => priced.has(c));
}
