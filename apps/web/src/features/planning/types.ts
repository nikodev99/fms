/** Mirrors of the server's PlanningViews (planning/api, ADR SaaS-013). Amounts: minor units; ratios: basis points. */

export const PLANNING_TABS = ["forecast", "vehicles", "expansion", "financing"] as const;
export type PlanningTab = (typeof PLANNING_TABS)[number];

export const SCENARIOS = ["PRUDENT", "BASE", "OPTIMISTIC"] as const;
export type Scenario = (typeof SCENARIOS)[number];

export interface AssumptionView {
    scenario: Scenario;
    collectionsBp: number;
    costsBp: number;
}

export interface MonthInputView {
    month: string;
    /** planned by the calendar (open days) */
    planned: number;
    /** planned × recovery rate */
    collections: number;
    salaries: number;
    operating: number;
    loans: number;
}

export interface ProjectionRow {
    month: string;
    collections: number;
    salaries: number;
    operating: number;
    loans: number;
    net: number;
    closing: number;
}

export interface ProjectionResult {
    scenario: Scenario;
    opening: number;
    rows: ProjectionRow[];
    minimum: number;
    firstNegative: string | null;
    closing: number;
}

export interface ForecastView {
    today: string;
    horizon: number;
    opening: number;
    rateBp: number;
    monthlyExpenses: number;
    inputs: MonthInputView[];
    assumptions: AssumptionView[];
    scenarios: ProjectionResult[];
    reserved: number | null;
    currency: string;
}

export type Signal = "REPAIR_THRESHOLD" | "LOSS_MAKING" | "BELOW_BREAK_EVEN" | "NO_PAYBACK";

export interface EconomicsRow {
    vehicleId: number;
    registration: string;
    activeDays: number;
    daysPerMonth: number;
    revenue: number;
    fixedCosts: number;
    variableDriverCost: number;
    breakEvenDaily: number | null;
    cashBreakEvenDaily: number | null;
    averageDaily: number | null;
    monthlyProfit: number;
    /** what the vehicle brings per month before interest, insurance and principal */
    monthlyContribution: number;
    lifetimeProfit: number;
    purchasePrice: number | null;
    roiBp: number | null;
    annualRoiBp: number | null;
    recovered: boolean;
    monthsToPayback: number | null;
    repairsLifetime: number;
    repairThreshold: number | null;
    signals: Signal[];
}

export interface VehiclesView {
    from: string;
    to: string;
    months: number;
    partial: boolean;
    since: string;
    rows: EconomicsRow[];
    currency: string;
}

/** Percentages as numbers (12.5 = 12,5 %); amounts in minor units. */
export interface ExpansionVehicle {
    label: string;
    count: number;
    price: number | null;
    downPayment: number | null;
    annualRate: number | null;
    loanMonths: number | null;
    fees: number | null;
    monthlyInsurance: number | null;
    dailyCollection: number | null;
    daysPerMonth: number | null;
    commission: number | null;
    fixedSalary: number | null;
    monthlyCosts: number | null;
}

export interface ExpansionRow {
    index: number;
    month: string;
    collections: number;
    driver: number;
    costs: number;
    instalments: number;
    purchase: number;
    net: number;
    cumulative: number;
    fleetNet: number | null;
    closing: number | null;
}

export interface ExpansionResult {
    scenario: Scenario;
    rows: ExpansionRow[];
    investment: number;
    monthlyNet: number;
    paybackMonth: number | null;
    minimum: number | null;
    firstNegative: string | null;
}

export interface ExpansionView {
    first: string;
    horizon: number;
    fleetMonths: number;
    scenarios: ExpansionResult[];
    currency: string;
}

export interface FinancingOffer {
    label: string;
    amount: number | null;
    annualRate: number | null;
    months: number | null;
    fees: number | null;
    monthlyInsurance: number | null;
}

export interface FinancingResult {
    label: string;
    amount: number;
    annualRate: number;
    months: number;
    fees: number;
    monthlyPayment: number;
    received: number;
    totalInterest: number;
    totalInsurance: number;
    totalPaid: number;
    costOfCredit: number;
    /** percent, 2 decimals */
    effectiveAnnualRate: number;
    coverageBp: number | null;
    monthlyMargin: number | null;
}

export interface FinancingView {
    offers: FinancingResult[];
    contribution: number | null;
    cheapest: string | null;
    lowestRate: string | null;
    currency: string;
}
