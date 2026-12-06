import { describe, expect, it } from "vitest";
import { format, t } from "./t";
import { formatMoney } from "../lib/format";
import { navItemFor } from "../app/navigation.tsx";

// Intl uses narrow no-break spaces (U+202F) as French thousands separators.
const normalise = (s: string) => s.replace(/[ ]/g, " ");

describe("t", () => {
    it("formats the desktop MessageFormat subset", () => {
        expect(normalise(t("validation.maxLength", 20))).toBe("20 caractères au maximum.");
        expect(t("vehicle.registration.taken", "BZ 1234 A")).toBe("L’immatriculation BZ 1234 A est déjà enregistrée.");
        expect(normalise(format("{0,number,integer} sur {1}", [1500000, "x"]))).toBe("1 500 000 sur x");
    });

    it("returns the key when a translation is missing, so it is visible", () => {
        expect(t("does.not.exist")).toBe("does.not.exist");
    });

    it("leaves a placeholder without argument untouched", () => {
        expect(format("{0} et {1}", ["a"])).toBe("a et {1}");
    });
});

describe("formatMoney", () => {
    it("shows XAF minor units as francs CFA without decimals", () => {
        expect(normalise(formatMoney(1500000, "XAF"))).toBe("1 500 000 FCFA");
    });

    it("handles currencies with decimals and empty values", () => {
        expect(normalise(formatMoney(1250, "EUR", 2))).toBe("12,50 €");
        expect(formatMoney(null, "XAF")).toBe("—");
    });
});

describe("navItemFor", () => {
    it("maps paths to the sidebar entry", () => {
        expect(navItemFor("/")?.id).toBe("dashboard");
        expect(navItemFor("/vehicles")?.id).toBe("vehicles");
        expect(navItemFor("/vehicles/12")?.id).toBe("vehicles");
        expect(navItemFor("/unknown")).toBeUndefined();
    });
});
