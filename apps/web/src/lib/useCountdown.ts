import { useEffect, useState } from "react";

/** Seconds left until `until` (ISO date or epoch ms), refreshed every second; 0 once passed. */
export function useCountdown(until: string | number | null): number {
    const target = until === null ? 0 : typeof until === "number" ? until : Date.parse(until);
    const compute = () => Math.max(0, Math.ceil((target - Date.now()) / 1000));
    const [left, setLeft] = useState(compute);
    useEffect(() => {
        setLeft(compute());
        if (target <= Date.now()) {
            return undefined;
        }
        const id = window.setInterval(() => {
            const next = compute();
            setLeft(next);
            if (next === 0) {
                window.clearInterval(id);
            }
        }, 1000);
        return () => window.clearInterval(id);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [target]);
    return left;
}
