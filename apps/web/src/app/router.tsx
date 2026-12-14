import { Outlet, createRootRoute, createRoute, createRouter, redirect } from "@tanstack/react-router";
import { z } from "zod";
import { AppShell } from "./layout/AppShell";
import { VehiclesPage } from "../features/vehicles/VehiclesPage";
import { VEHICLE_STATUSES } from "../features/vehicles/types";
import { DriversPage } from "../features/drivers/DriversPage";
import { DRIVER_STATUSES } from "../features/drivers/types";
import { MaintenancePage } from "../features/maintenance/MaintenancePage";
import { DocumentsPage } from "../features/docs/DocumentsPage";
import { AccountsPage } from "../features/treasury/AccountsPage";
import { TransactionsPage } from "../features/treasury/TransactionsPage";
import { CashPage } from "../features/cash/CashPage";
import { CollectionsPage } from "../features/collections/CollectionsPage";
import { DashboardPage } from "../features/dashboard/DashboardPage";
import { PayrollPage } from "../features/payroll/PayrollPage";
import { LoansPage } from "../features/loans/LoansPage";
import { FundsPage } from "../features/funds/FundsPage";
import { ReportsPage } from "../features/reports/ReportsPage";
import { REPORT_TABS } from "../features/reports/types";
import { PlanningPage } from "../features/planning/PlanningPage";
import { PLANNING_TABS } from "../features/planning/types";
import { DOCUMENT_STATUSES } from "../features/docs/types";
import { AuthLayout } from "../features/auth/AuthLayout";
import { LoginPage } from "../features/auth/LoginPage";
import { SignupPage } from "../features/auth/SignupPage";
import { VerifyEmailPage } from "../features/auth/VerifyEmailPage";
import { ForgotPasswordPage, ResetPasswordPage } from "../features/auth/PasswordPages";
import { OnboardingLayout, PendingPage } from "../features/onboarding/OnboardingLayout";
import { ChoosePlanPage } from "../features/onboarding/ChoosePlanPage";
import { PaymentPage } from "../features/onboarding/PaymentPage";
import { SETTINGS_TABS, SettingsPage } from "../features/settings/SettingsPage";
import { TeamPage } from "../features/team/TeamPage";
import { ProfilePage } from "../features/profile/ProfilePage";
import { EmailConfirmPage } from "../features/profile/EmailConfirmPage";
import { InvitationPage } from "../features/auth/InvitationPage";
import { getSession, restoreSession, signOutReason } from "../lib/session";

/** Validates search params with zod; invalid values are dropped instead of crashing the page. */
function searchOf<T extends z.ZodType<object>>(schema: T) {
    return (search: Record<string, unknown>): z.output<T> => {
        const parsed = schema.safeParse(search);
        return parsed.success ? parsed.data : schema.parse({});
    };
}

/** Signed-in areas. The first call waits for the refresh cookie to be tried (page load). */
async function requireSession({ location }: { location: { href: string } }) {
    await restoreSession();
    if (!getSession().me) {
        throw redirect({ to: "/connexion", search: { redirect: location.href, reason: signOutReason() ?? undefined } });
    }
}

/** Sign-in pages make no sense once signed in. */
async function redirectIfSignedIn() {
    await restoreSession();
    if (getSession().me) {
        throw redirect({ to: "/" });
    }
}

const rootRoute = createRootRoute({ component: Outlet });

// ---------------------------------------------------------------- public: sign-in, sign-up, forgotten password
const publicLayout = createRoute({
    getParentRoute: () => rootRoute,
    id: "public",
    component: AuthLayout,
    beforeLoad: redirectIfSignedIn,
});

const loginRoute = createRoute({
    getParentRoute: () => publicLayout,
    path: "/connexion",
    validateSearch: searchOf(z.object({ redirect: z.string().optional(), reason: z.enum(["idle"]).optional() })),
    component: LoginPage,
});

// ---------------------------------------------------------------- e-mail links: work signed in or not
const neutralLayout = createRoute({ getParentRoute: () => rootRoute, id: "neutral", component: AuthLayout });
const tokenSearch = searchOf(z.object({ token: z.string().optional() }));

// ---------------------------------------------------------------- signed in, before the subscription exists
const onboardingLayout = createRoute({
    getParentRoute: () => rootRoute,
    id: "onboarding",
    component: OnboardingLayout,
    beforeLoad: requireSession,
});

const paymentRoute = createRoute({
    getParentRoute: () => onboardingLayout,
    path: "/abonnement/paiement",
    validateSearch: searchOf(z.object({
        plan: z.string().default(""),
        cycle: z.enum(["MONTHLY", "QUARTERLY", "SEMI_ANNUAL", "ANNUAL"]).default("MONTHLY"),
    })),
    component: PaymentPage,
});

// ---------------------------------------------------------------- the application
const appLayout = createRoute({
    getParentRoute: () => rootRoute,
    id: "app",
    component: AppShell,
    beforeLoad: requireSession,
});

/** Filters live in the URL: shareable, kept on reload, typed and validated. */
const vehiclesRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/vehicles",
    validateSearch: searchOf(z.object({ q: z.string().optional(), status: z.enum(VEHICLE_STATUSES).optional() })),
    component: VehiclesPage,
});

const driversRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/drivers",
    validateSearch: searchOf(z.object({
        q: z.string().optional(),
        status: z.enum(DRIVER_STATUSES).optional(),
        tab: z.enum(["assignments"]).optional(),
    })),
    component: DriversPage,
});

const maintenanceRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/maintenance",
    validateSearch: searchOf(z.object({ tab: z.enum(["events", "repairs"]).optional() })),
    component: MaintenancePage,
});

const documentsRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/documents",
    validateSearch: searchOf(z.object({
        subject: z.enum(["VEHICLE", "DRIVER"]).optional(),
        status: z.enum(DOCUMENT_STATUSES).optional(),
        attention: z.boolean().optional(),
    })),
    component: DocumentsPage,
});

const cashRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/cash",
    validateSearch: searchOf(z.object({ tab: z.enum(["closings"]).optional() })),
    component: CashPage,
});

const collectionsRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/collections",
    validateSearch: searchOf(z.object({ tab: z.enum(["calendar", "accounts"]).optional() })),
    component: CollectionsPage,
});

const transactionsRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/transactions",
    component: TransactionsPage,
});

const accountsRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/accounts",
    validateSearch: searchOf(z.object({ tab: z.enum(["transfers"]).optional() })),
    component: AccountsPage,
});

const dashboardRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/",
    component: DashboardPage,
});

const payrollRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/payroll",
    validateSearch: searchOf(z.object({ tab: z.enum(["advances", "employees"]).optional(), self: z.boolean().optional() })),
    component: PayrollPage,
});

const loansRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/loans",
    component: LoansPage,
});

const settingsRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/settings",
    validateSearch: searchOf(z.object({ tab: z.enum(SETTINGS_TABS).optional() })),
    component: SettingsPage,
});

// owner only: the others are sent back to the dashboard (the server answers 403 anyway)
const teamRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/team",
    beforeLoad: () => {
        if (getSession().me?.role !== "OWNER") {
            throw redirect({ to: "/" });
        }
    },
    component: TeamPage,
});

// owner and accountant (the payroll and finance readers): the others are sent back to the dashboard
const financeReaders = () => {
    const role = getSession().me?.role;
    if (role !== "OWNER" && role !== "ACCOUNTANT") {
        throw redirect({ to: "/" });
    }
};

const fundsRoute = createRoute({ getParentRoute: () => appLayout, path: "/funds", beforeLoad: financeReaders,
    component: FundsPage });

const reportsRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/reports",
    beforeLoad: financeReaders,
    validateSearch: searchOf(z.object({ tab: z.enum(REPORT_TABS).optional() })),
    component: ReportsPage,
});

const planningRoute = createRoute({
    getParentRoute: () => appLayout,
    path: "/planning",
    beforeLoad: financeReaders,
    validateSearch: searchOf(z.object({ tab: z.enum(PLANNING_TABS).optional() })),
    component: PlanningPage,
});

const profileRoute = createRoute({ getParentRoute: () => appLayout, path: "/profile", component: ProfilePage });

const routeTree = rootRoute.addChildren([
    publicLayout.addChildren([
        loginRoute,
        createRoute({ getParentRoute: () => publicLayout, path: "/inscription", component: SignupPage }),
        createRoute({ getParentRoute: () => publicLayout, path: "/mot-de-passe/oublie", component: ForgotPasswordPage }),
    ]),
    neutralLayout.addChildren([
        createRoute({ getParentRoute: () => neutralLayout, path: "/inscription/confirmer", validateSearch: tokenSearch,
            component: VerifyEmailPage }),
        createRoute({ getParentRoute: () => neutralLayout, path: "/mot-de-passe/nouveau", validateSearch: tokenSearch,
            component: ResetPasswordPage }),
        createRoute({ getParentRoute: () => neutralLayout, path: "/invitation", validateSearch: tokenSearch,
            component: InvitationPage }),
        createRoute({ getParentRoute: () => neutralLayout, path: "/profil/email", validateSearch: tokenSearch,
            component: EmailConfirmPage }),
    ]),
    onboardingLayout.addChildren([
        createRoute({ getParentRoute: () => onboardingLayout, path: "/abonnement/choisir", component: ChoosePlanPage }),
        paymentRoute,
        createRoute({ getParentRoute: () => onboardingLayout, path: "/abonnement/en-attente", component: PendingPage }),
    ]),
    appLayout.addChildren([
        dashboardRoute,
        cashRoute,
        collectionsRoute,
        transactionsRoute,
        vehiclesRoute,
        driversRoute,
        maintenanceRoute,
        documentsRoute,
        accountsRoute,
        payrollRoute,
        loansRoute,
        fundsRoute,
        reportsRoute,
        planningRoute,
        settingsRoute,
        teamRoute,
        profileRoute,
    ]),
]);

export const router = createRouter({ routeTree, defaultPreload: "intent" });

declare module "@tanstack/react-router" {
    interface Register {
        router: typeof router;
    }
}
