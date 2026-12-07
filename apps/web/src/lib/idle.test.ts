import { describe, expect, it } from "vitest";
import { REPORT_EVERY_MS, idlePhase, reportDue, warningMs } from "./idle";

const MIN = 60_000;

describe("inactivity sign-out rules", () => {
    it("warns one minute before for every allowed delay (5 to 60 min)", () => {
        expect(warningMs(5 * MIN)).toBe(MIN);
        expect(warningMs(30 * MIN)).toBe(MIN);
        expect(warningMs(60 * MIN)).toBe(MIN);
    });

    it("shortens the warning to a fifth of a very short delay", () => {
        expect(warningMs(MIN)).toBe(12_000);
    });

    it("stays active until the warning window", () => {
        expect(idlePhase(29 * MIN - 1, 0, 30 * MIN)).toEqual({ kind: "active" });
    });

    it("enters the warning with the remaining time", () => {
        expect(idlePhase(29 * MIN, 0, 30 * MIN)).toEqual({ kind: "warning", remainingMs: MIN });
        expect(idlePhase(30 * MIN - 1_000, 0, 30 * MIN)).toEqual({ kind: "warning", remainingMs: 1_000 });
    });

    it("expires exactly at the delay and after it (sleeping laptop)", () => {
        expect(idlePhase(30 * MIN, 0, 30 * MIN)).toEqual({ kind: "expired" });
        expect(idlePhase(5 * 60 * MIN, 0, 30 * MIN)).toEqual({ kind: "expired" });
    });

    it("counts from the last activity", () => {
        const last = 10 * MIN;
        expect(idlePhase(last + 20 * MIN, last, 30 * MIN)).toEqual({ kind: "active" });
    });

    it("reports activity to the server at most once a minute", () => {
        expect(reportDue(REPORT_EVERY_MS - 1, 0)).toBe(false);
        expect(reportDue(REPORT_EVERY_MS, 0)).toBe(true);
        expect(reportDue(Date.now(), 0)).toBe(true);
    });
});
