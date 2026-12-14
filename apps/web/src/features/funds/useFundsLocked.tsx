import { useFeature } from "../settings/access";
import { useSession } from "@/lib/session";
import { useFundsStatus } from "./api";

/**
 * The envelopes are locked for this organisation (ADR SaaS-011 §4): Basic and never used under Standard. Frozen
 * envelopes (Basic after Standard) stay open, read only. Only the owner and the accountant read them.
 */
export function useFundsLocked(): { locked: boolean; availableIn: string[] } {
    const { me } = useSession();
    const reader = me?.role === "OWNER" || me?.role === "ACCOUNTANT";
    const feature = useFeature("fund_accounting");
    const asks = reader && !feature.loading && !feature.entitled;
    const status = useFundsStatus(asks);
    return { locked: asks && status.data?.history === false, availableIn: feature.availableIn };
}
