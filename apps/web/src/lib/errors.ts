import { ApiError, NetworkError } from "./api";
import { hasKey, t } from "../i18n/t";

/** "45 s", "3 min", "1 h 05". */
export function formatWait(seconds: number): string {
    if (seconds < 60) {
        return `${seconds} s`;
    }
    const minutes = Math.ceil(seconds / 60);
    return minutes < 60 ? `${minutes} min` : `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

/** "STANDARD" → "Standard": plan codes of gu-subscription shown in messages. */
export function planLabel(code: string): string {
    return code.charAt(0) + code.slice(1).toLowerCase();
}

/** User-facing message for any error thrown by `api()`, `post()`, `put()` (axios client of api.ts). */
export function errorMessage(error: unknown): string {
    if (error instanceof NetworkError) {
        return t("error.network");
    }
    if (error instanceof ApiError) {
        const code = error.code;
        const p = error.problem;
        switch (code) {
            case "limit_exceeded":
                return t("error.limit_exceeded", p["max"]);
            case "account_locked":
                return t("error.account_locked", formatWait(Number(p["retryAfterSeconds"] ?? 60)));
            case "code_invalid":
                return t("error.code_invalid", p["attemptsLeft"]);
            case "too_soon":
                return t("error.too_soon", p["retryAfterSeconds"]);
            case "feature_not_entitled": {
                const plans = Array.isArray(p["availableIn"]) ? (p["availableIn"] as string[]) : [];
                return plans.length > 0
                    ? t("error.feature_not_entitled.in", plans.map(planLabel).join(", "))
                    : t("error.feature_not_entitled");
            }
            default:
                break;
        }
        if (code && hasKey(`error.${code}`)) {
            return t(`error.${code}`);
        }
        return error.message || t("error.unexpected");
    }
    return t("error.unexpected");
}
