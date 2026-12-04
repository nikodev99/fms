import { useQuery } from "@tanstack/react-query";
import { api, post, put } from "@/lib/api.ts";

export type BillingCycle = "MONTHLY" | "QUARTERLY" | "SEMI_ANNUAL" | "ANNUAL";
export type PaymentMethod = "MTN_MOMO" | "AIRTEL_MONEY" | "CARD";
export type SubscriptionStatus = "TRIALING" | "ACTIVE" | "GRACE" | "EXPIRED" | "CANCELLED";

export const CYCLE_ORDER: BillingCycle[] = ["MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL"];
export const MOBILE_MONEY: PaymentMethod[] = ["MTN_MOMO", "AIRTEL_MONEY"];

export interface MoneyView {
    amountMinor: number;
    currency: string;
}

/** GET /api/subscription/plans (gu-subscription). A null limit is unlimited. */
export interface PlanView {
    code: string;
    name: string;
    description: string | null;
    rank: number;
    trialEligible: boolean;
    features: string[];
    limits: Record<string, number | null>;
    prices: Partial<Record<BillingCycle, MoneyView>>;
}

/** GET /api/subscription/current (gu-subscription). */
export interface CurrentSubscription {
    plan: string;
    planName: string;
    status: SubscriptionStatus;
    canWrite: boolean;
    billingCycle: BillingCycle | null;
    trialEndsAt: string | null;
    currentPeriodEnd: string | null;
}

export interface PreferenceView {
    autoRenew: boolean;
    plan: string | null;
    billingCycle: BillingCycle | null;
    paymentMethod: PaymentMethod | null;
    payerPhone: string | null;
    consentedAt: string | null;
    version: number;
}

export interface BillingOptions {
    trial: { available: boolean; plan: string; days: number };
    paymentMethods: PaymentMethod[];
    checkoutMode: "SIMULATED" | "GU_PAY" | "UNAVAILABLE";
    defaultPayerPhone: string | null;
    preference: PreferenceView | null;
}

export interface PaymentChoice {
    plan: string;
    billingCycle: BillingCycle;
    paymentMethod: PaymentMethod;
    payerPhone: string | null;
}

export interface CheckoutView {
    status: "PAID" | "REDIRECT";
    redirectUrl: string | null;
    invoiceNumber: string;
    amount: number;
    currency: string;
    plan: string;
    billingCycle: BillingCycle;
}

export const subscriptionKeys = {
    current: ["subscription", "current"] as const,
    plans: ["subscription", "plans"] as const,
    options: ["billing", "options"] as const,
};

export function useCurrentSubscription() {
    return useQuery({
        queryKey: subscriptionKeys.current,
        queryFn: () => api<CurrentSubscription>("/api/subscription/current"),
        staleTime: 60_000,
        retry: false,
    });
}

export function usePlans() {
    return useQuery({
        queryKey: subscriptionKeys.plans,
        queryFn: () => api<PlanView[]>("/api/subscription/plans"),
        staleTime: 5 * 60_000,
        select: (plans) => [...plans].sort((a, b) => a.rank - b.rank),
    });
}

export function useBillingOptions() {
    return useQuery({ queryKey: subscriptionKeys.options, queryFn: () => api<BillingOptions>("/api/billing/options") });
}

export const billingApi = {
    startTrial: (request: { autoRenew: boolean } & Partial<PaymentChoice>) =>
        post<PreferenceView>("/api/billing/trial", request),
    checkout: (choice: PaymentChoice) => post<CheckoutView>("/api/billing/checkout", choice),
    updatePreference: (request: { autoRenew: boolean; version: number | null } & Partial<PaymentChoice>) =>
        put<PreferenceView>("/api/billing/preference", request),
};
