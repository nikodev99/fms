import { describe, expect, it } from "vitest";
import { addedFeatures, limitLines, pricedCycles } from "./planContent.ts";
import type { PlanView } from "./api";

const plan = (code: string, rank: number, features: string[], limits: Record<string, number | null>,
              prices: PlanView["prices"] = {}): PlanView =>
    ({ code, name: code, description: null, rank, trialEligible: false, features, limits, prices });

describe("plan content", () => {
    const basic = plan("BASIC", 10, [], { active_vehicles: 5, users: 2, locations: 1, storage_mb: 1024 },
        { MONTHLY: { amountMinor: 1000, currency: "XAF" } });
    const standard = plan("STANDARD", 20, ["mobile_money_payouts", "some_technical_flag"],
        { active_vehicles: 25, users: 5, locations: 1, storage_mb: 10240 },
        { MONTHLY: { amountMinor: 2000, currency: "XAF" }, ANNUAL: { amountMinor: 20000, currency: "XAF" } });
    const premium = plan("PREMIUM", 30, ["mobile_money_payouts", "some_technical_flag", "api_access"],
        { active_vehicles: 100, users: 15, locations: null, storage_mb: 51200 });

    it("lists only what a plan adds to the one below, with a label", () => {
        expect(addedFeatures(standard, basic)).toEqual(["Paiement des salaires par Mobile Money"]);
        expect(addedFeatures(premium, standard)).toEqual(["Accès API"]);
    });

    it("reads limits, null meaning unlimited", () => {
        expect(limitLines(premium)).toEqual([
            "100 véhicules en flotte", "15 utilisateurs", "Sites d’exploitation multiples", "50 Go de documents"]);
        expect(limitLines(basic)[3]).toBe("1 Go de documents");
    });

    it("offers only cycles that have a price somewhere, in calendar order", () => {
        expect(pricedCycles([premium, standard, basic])).toEqual(["MONTHLY", "ANNUAL"]);
        expect(pricedCycles([premium])).toEqual([]);
    });
});
