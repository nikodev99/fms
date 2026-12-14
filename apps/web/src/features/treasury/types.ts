/** Mirrors of the server's treasury views (finance/api). Amounts are minor units of `currency`. */
export const ACCOUNT_TYPES = ["CASH", "MOBILE_MONEY", "BANK", "OTHER"] as const;
export type AccountType = (typeof ACCOUNT_TYPES)[number];
export type Direction = "INFLOW" | "OUTFLOW";
export type TransactionNature =
    | "OPERATING" | "FINANCIAL_CHARGE" | "PAYROLL" | "DRIVER_ACCOUNT" | "FINANCING" | "INVESTMENT" | "TRANSFER";
export const TRANSACTION_SOURCES = [
    "MANUAL", "COLLECTION", "TRANSFER", "CASH_CLOSING", "MAINTENANCE", "PAYROLL", "ADVANCE", "LOAN",
    "LOAN_DISBURSEMENT", "DEPOSIT",
] as const;
export type TransactionSource = (typeof TRANSACTION_SOURCES)[number];

export interface Account {
    id: number;
    version: number;
    name: string;
    type: AccountType;
    openingBalance: number;
    openingDate: string;
    includedInConsolidated: boolean;
    overdraftAllowed: boolean;
    active: boolean;
    notes: string | null;
    /** Opening balance + ledger, computed by the server. */
    balance: number;
    /** Opening balance, opening date and type are then fixed. */
    hasMovements: boolean;
    /** Last day locked by a closing. */
    lockedThrough: string | null;
    currency: string;
}

export interface Accounts {
    accounts: Account[];
    consolidated: number;
    currency: string;
}

export interface AccountRequest {
    version?: number;
    name: string;
    type: AccountType;
    openingBalance: number | null;
    openingDate: string | null;
    includedInConsolidated: boolean;
    overdraftAllowed: boolean;
    active: boolean;
    notes: string | null;
}

export interface Transaction {
    id: number;
    date: string;
    recordedAt: string;
    direction: Direction;
    categoryId: number;
    categoryName: string;
    nature: TransactionNature;
    accountId: number;
    accountName: string;
    amount: number;
    vehicleId: number | null;
    registration: string | null;
    driverId: number | null;
    driverName: string | null;
    label: string | null;
    reference: string | null;
    source: TransactionSource;
    sourceId: number | null;
    reversalOfId: number | null;
    reversedById: number | null;
    userName: string;
    /** Message key: why it cannot be reversed from the Transactions screen; null = it can (owner). */
    reversalRefusal: string | null;
    currency: string;
}

/** Entries of a period and their totals (internal transfers excluded), computed by the server. */
export interface Transactions {
    rows: Transaction[];
    inflows: number;
    outflows: number;
    net: number;
    currency: string;
}

export interface TransactionRequest {
    date: string | null;
    direction: Direction;
    categoryId: number | null;
    accountId: number | null;
    amount: number | null;
    vehicleId: number | null;
    driverId: number | null;
    label: string | null;
    reference: string | null;
    /** Funds (Standard): the fund that pays an outflow; null = the default (category's fund, else the owner's), 0 = the owner's. */
    fundId?: number | null;
    /** The document an outflow pays: renewed with these dates (ADR SaaS-014). */
    document?: DocumentPayment | null;
}

export interface DocumentPayment {
    typeId: number;
    subject: "VEHICLE" | "DRIVER";
    /** blank keeps the current document's number */
    number: string | null;
    /** null = the transaction's date */
    issuedOn: string | null;
    expiresOn: string | null;
}

export interface Transfer {
    id: number;
    version: number;
    date: string;
    fromAccountId: number;
    fromAccountName: string;
    toAccountId: number;
    toAccountName: string;
    amount: number;
    fee: number | null;
    label: string | null;
    reference: string | null;
    status: "VALID" | "REVERSED";
    reversalReason: string | null;
    userName: string;
    recordedAt: string;
    currency: string;
}

export interface TransferRequest {
    date: string | null;
    fromAccountId: number | null;
    toAccountId: number | null;
    amount: number | null;
    fee: number | null;
    label: string | null;
    reference: string | null;
}

export interface Closing {
    id: number;
    accountId: number;
    accountName: string;
    periodStart: string;
    date: string;
    openingBalance: number;
    inflows: number;
    outflows: number;
    transfersIn: number;
    transfersOut: number;
    expected: number;
    actual: number;
    difference: number;
    explanation: string | null;
    cashier: string;
    closedAt: string;
    status: "CLOSED" | "REOPENED";
    reopenReason: string | null;
    reopenedAt: string | null;
    /** Last closing in force of its account: the only one that can be reopened (owner). */
    canReopen: boolean;
    /** Notes and coins counted (cash accounts); empty when the closing was not counted. */
    count: CountView[];
    currency: string;
}

export type DenominationKind = "NOTE" | "COIN";

export interface Denomination {
    kind: DenominationKind;
    value: number;
}

export interface CountLine extends Denomination {
    quantity: number;
}

export interface CountView extends CountLine {
    amount: number;
}

export type ClosingState = "NOT_STARTED" | "DUE" | "RUNNING";

export interface ClosingRow {
    accountId: number;
    accountName: string;
    accountType: AccountType;
    state: ClosingState;
    periodStart: string | null;
    periodEnd: string | null;
    /** Last day the figures cover (today while the period runs). */
    figuresTo: string | null;
    opening: number | null;
    inflows: number | null;
    outflows: number | null;
    transfersIn: number | null;
    transfersOut: number | null;
    expected: number | null;
    late: number;
    pendingPoints: number;
    last: Closing | null;
    /** Cash account whose currency has a known range of notes and coins. */
    countable: boolean;
    /** The last closing was not counted: this one must be (one uncounted closing is tolerated, not two in a row). */
    countRequired: boolean;
    /** Notes then coins, largest first. */
    denominations: Denomination[];
    currency: string;
}

export interface CloseRequest {
    accountId: number;
    periodEnd: string;
    actual: number | null;
    explanation: string | null;
    /** Quantities counted (zeros left out); empty without a count. */
    count: CountLine[];
}

export interface PaymentRequest {
    accountId: number | null;
    date: string | null;
    amount: number | null;
    reference: string | null;
}
