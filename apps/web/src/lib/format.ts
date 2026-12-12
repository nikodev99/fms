import dayjs from "dayjs";

/** Dates on screen use jj/mm/aaaa, like the desktop; the API exchanges ISO yyyy-MM-dd. */
export const DATE_FORMAT = "DD/MM/YYYY";
export const API_DATE_FORMAT = "YYYY-MM-DD";

const integer = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 0 });

/**
 * Formats an amount given in MINOR units (as stored and returned by the API). Amounts are never computed in the
 * browser; this only displays them. XAF has 0 decimals, so 1 500 000 minor = "1 500 000 FCFA".
 */
export function formatMoney(minor: number | null | undefined, currency: string, fractionDigits = 0): string {
    if (minor === null || minor === undefined) {
        return "—";
    }
    const major = fractionDigits === 0 ? minor : minor / 10 ** fractionDigits;
    return new Intl.NumberFormat("fr-FR", {
        style: "currency",
        currency,
        minimumFractionDigits: fractionDigits,
        maximumFractionDigits: fractionDigits,
    }).format(major);
}

export function formatInteger(value: number | null | undefined): string {
    return value === null || value === undefined ? "—" : integer.format(value);
}

export function formatDate(iso: string | null | undefined): string {
    return iso ? dayjs(iso).format(DATE_FORMAT) : "—";
}

/** An instant in the browser's time: "09/12/2026 14:05". */
export function formatDateTime(iso: string | null | undefined): string {
    return iso ? dayjs(iso).format(`${DATE_FORMAT} HH:mm`) : "—";
}

/** A ratio in basis points as a percentage ("12,5 %"), "—" when unknown. */
export function formatBp(bp: number | null | undefined, fractionDigits = 1): string {
    if (bp === null || bp === undefined) {
        return "—";
    }
    return `${(bp / 100).toLocaleString("fr-FR", { maximumFractionDigits: fractionDigits })} %`;
}

/** A change in basis points with its sign ("+8,2 %"), "—" when unknown. */
export function formatChangeBp(bp: number | null | undefined): string {
    if (bp === null || bp === undefined) {
        return "—";
    }
    return `${bp > 0 ? "+" : bp < 0 ? "−" : ""}${formatBp(Math.abs(bp))}`;
}
