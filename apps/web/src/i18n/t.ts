import { fr } from "./fr";

const numberFormat = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 0 });

/**
 * Translates a message key with positional arguments, Java MessageFormat style (the subset the desktop uses):
 * {0} → the argument as text, {0,number,integer} → French integer formatting. Unknown keys are returned as-is,
 * so a missing translation is visible instead of silently blank.
 */
export function t(key: string, ...args: unknown[]): string {
    const template = fr[key];
    if (template === undefined) {
        return key;
    }
    return format(template, args);
}

export function format(template: string, args: readonly unknown[]): string {
    return template.replace(/\{(\d+)(?:,number(?:,integer)?)?\}/g, (match, index: string) => {
        const value = args[Number(index)];
        if (value === undefined || value === null) {
            return match;
        }
        if (match.includes(",number")) {
            const n = typeof value === "number" ? value : Number(value);
            return Number.isFinite(n) ? numberFormat.format(n) : String(value);
        }
        return String(value);
    });
}

export function hasKey(key: string): boolean {
    return key in fr;
}
