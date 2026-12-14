import { lazy, Suspense, type ReactNode } from "react";
import { Skeleton, Typography } from "antd";
import type { Scenario } from "./types";
import { t } from "@/i18n/t.ts";

// the chart library is loaded with the charts only (separate chunk)
export const ScenarioLines = lazy(() => import("./PlanningCharts").then((m) => ({ default: m.ScenarioLines })));

export function ChartSlot({ children }: { children: ReactNode }) {
    return <Suspense fallback={<Skeleton.Node active style={{ width: "100%", height: 240 }} />}>{children}</Suspense>;
}

export function Intro({ children }: { children: ReactNode }) {
    return <Typography.Paragraph type="secondary" style={{ marginBottom: 12 }}>{children}</Typography.Paragraph>;
}

/** Scenario as a coloured dot and its name: the colour is never the only cue. */
export function ScenarioName({ scenario }: { scenario: Scenario }) {
    return (
        <span className="fms-scenario">
      <span className={`fms-scenario-dot fms-scenario-${scenario.toLowerCase()}`} aria-hidden />
            {t(`planning.scenario.${scenario}`)}
    </span>
    );
}
