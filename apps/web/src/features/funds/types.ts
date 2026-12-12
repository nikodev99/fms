/** Mirrors of the server's FundViews (fund/api): funds (GL) of ADR SaaS-009. Amounts: minor units of `currency`. */
import type { AllocationBasis, AllocationPurpose } from "../settings/api";

export type FundKind = "PROVISION" | "PAYROLL" | "LOAN";
export type FundEntryKind = "ALLOCATION" | "SPENDING" | "REVERSAL" | "TRANSFER";

/** A fund with its balance today and its movements of the month (spent: outflows paid, reversals deducted). */
export interface Fund {
    id: number;
    kind: FundKind;
    name: string;
    active: boolean;
    allocationRuleId: number | null;
    basis: AllocationBasis | null;
    purpose: AllocationPurpose | null;
    loanId: number | null;
    balance: number;
    allocated: number;
    spent: number;
    transferred: number;
    negative: boolean;
    categoryIds: number[];
}

export interface CategoryLink {
    id: number;
    name: string;
    /** Fund that pays it by default; null = the owner's. */
    fundId: number | null;
}

export interface FundsOverview {
    /** The plan has fund_accounting; false: the history only, nothing shared out nor followed. */
    enabled: boolean;
    loansEnabled: boolean;
    month: string;
    consolidated: number;
    reserved: number;
    /** The owner's fund: consolidated − reserved. */
    owner: number;
    funds: Fund[];
    categories: CategoryLink[];
    currency: string;
}

export interface FundEntry {
    id: number;
    date: string;
    kind: FundEntryKind;
    amount: number;
    /** Message key of the basis of an allocation (fund.basis.*). */
    basis: string | null;
    label: string;
    transactionId: number | null;
    peerName: string | null;
    withOwner: boolean;
    createdBy: string;
    createdAt: string;
}

/** null = the owner's fund. */
export interface FundTransferRequest {
    fromFundId: number | null;
    toFundId: number | null;
    amount: number | null;
    label: string | null;
}
