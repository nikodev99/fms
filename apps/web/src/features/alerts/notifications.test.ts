import { describe, expect, it } from "vitest";
import { GROUP_ABOVE, plan, remember, unseen } from "./notifications";
import { fixPaths, onFixPath, type AppAlert } from "./types";

function alert(key: string, severity: AppAlert["severity"] = "WARNING", route = "documents"): AppAlert {
    return {
        key, severity, kind: "DOCUMENT", route, titleKey: "t", titleArgs: [], detailKey: "d", detailArgs: [],
        vehicleId: null, driverId: null, date: null, canFix: true, blocking: severity === "CRITICAL", outOfService: null,
    };
}

const text = (a: AppAlert) => ({ title: `T ${a.key}`, detail: `D ${a.key}` });
const summary = (critical: number, total: number) => ({ title: `${critical}/${total}`, body: "b" });

describe("browser notifications", () => {
    it("notifies only alerts this browser has not shown, never INFO", () => {
        const alerts = [alert("a"), alert("b", "CRITICAL"), alert("c", "INFO")];
        expect(unseen(alerts, new Set(["a"])).map((a) => a.key)).toEqual(["b"]);
    });

    it("remembers the current alerts only, so a handled alert that comes back is shown again", () => {
        expect(remember([alert("a"), alert("b")])).toEqual(["a", "b"]);
    });

    it("gives one notification per alert up to the limit", () => {
        const planned = plan([alert("a"), alert("b")], text, summary);
        expect(planned.map((p) => p.title)).toEqual(["T a", "T b"]);
        expect(planned[0]?.tag).toBe("fms-alert-a");
    });

    it("summarises beyond the limit, counting the critical ones", () => {
        const many = Array.from({ length: GROUP_ABOVE + 1 }, (_, i) => alert(`k${i}`, i === 0 ? "CRITICAL" : "WARNING"));
        const planned = plan(many, text, summary);
        expect(planned).toHaveLength(1);
        expect(planned[0]?.title).toBe(`1/${GROUP_ABOVE + 1}`);
    });

    it("plans nothing without new alerts", () => {
        expect(plan([], text, summary)).toEqual([]);
    });
});

describe("blocking gate", () => {
    it("leaves the pages that fix the alerts open, plus vehicles and drivers", () => {
        const paths = fixPaths([alert("x", "CRITICAL", "maintenance")]);
        expect(onFixPath("/maintenance", paths)).toBe(true);
        expect(onFixPath("/vehicles", paths)).toBe(true);
        expect(onFixPath("/drivers", paths)).toBe(true);
        expect(onFixPath("/documents", paths)).toBe(false);
        expect(onFixPath("/", paths)).toBe(false);
    });

    it("opens nothing extra when nothing blocks", () => {
        expect(fixPaths([]).size).toBe(0);
    });

    it("sends the start date to Settings", () => {
        expect(onFixPath("/settings", fixPaths([alert("start", "CRITICAL", "settings")]))).toBe(true);
    });
});
