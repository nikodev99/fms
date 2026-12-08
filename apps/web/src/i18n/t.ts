import { fr } from "./fr";

const numberFormat = new Intl.NumberFormat("fr-FR", { maximumFractionDigits: 0 });

/**
 * Translates a message key with positional arguments, Java MessageFormat style (the subset the desktop uses):
 * {0} → the argument as text, {0,number,integer} → French integer formatting, {0,choice,0#none|1#one|1<{0} many}
 * → the branch for the number. Unknown keys are returned as-is, so a missing translation is visible instead of
 * silently blank.
 */
export function t(key: string, ...args: unknown[]): string {
    const template = fr[key];
    if (template === undefined) {
        return key;
    }
    return format(template, args);
}

export function format(template: string, args: readonly unknown[]): string {
    let out = "";
    let i = 0;
    while (i < template.length) {
        const open = template.indexOf("{", i);
        if (open < 0) {
            out += template.slice(i);
            break;
        }
        out += template.slice(i, open);
        const close = matchingBrace(template, open);
        if (close < 0) {
            out += template.slice(open);
            break;
        }
        out += placeholder(template.slice(open + 1, close), template.slice(open, close + 1), args);
        i = close + 1;
    }
    return out;
}

/** Index of the "}" closing the "{" at {@code open}, nested braces included; -1 if none. */
function matchingBrace(text: string, open: number): number {
    let depth = 0;
    for (let k = open; k < text.length; k++) {
        if (text[k] === "{") {
            depth++;
        } else if (text[k] === "}") {
            depth--;
            if (depth === 0) {
                return k;
            }
        }
    }
    return -1;
}

function placeholder(body: string, original: string, args: readonly unknown[]): string {
    const match = /^(\d+)(?:,(number|choice)(?:,([\s\S]*))?)?$/.exec(body);
    if (!match) {
        return original;
    }
    const value = args[Number(match[1])];
    if (value === undefined || value === null) {
        return original;
    }
    if (match[2] === "number") {
        const n = typeof value === "number" ? value : Number(value);
        return Number.isFinite(n) ? numberFormat.format(n) : String(value);
    }
    if (match[2] === "choice") {
        return format(choose(match[3] ?? "", Number(value)), args);
    }
    return String(value);
}

/** "0#none|1#one|1<many" (Java ChoiceFormat): the last branch whose limit the number reaches, else the first. */
function choose(spec: string, n: number): string {
    let chosen: string | null = null;
    let first: string | null = null;
    for (const branch of splitBranches(spec)) {
        const m = /^(-?\d+(?:\.\d+)?)([#<])([\s\S]*)$/.exec(branch);
        if (!m) {
            continue;
        }
        const text = m[3] ?? "";
        first ??= text;
        const limit = Number(m[1]);
        if (m[2] === "#" ? n >= limit : n > limit) {
            chosen = text;
        }
    }
    return chosen ?? first ?? "";
}

/** Splits on "|" outside nested braces. */
function splitBranches(spec: string): string[] {
    const parts: string[] = [];
    let depth = 0;
    let start = 0;
    for (let k = 0; k < spec.length; k++) {
        const c = spec[k];
        if (c === "{") depth++;
        else if (c === "}") depth--;
        else if (c === "|" && depth === 0) {
            parts.push(spec.slice(start, k));
            start = k + 1;
        }
    }
    parts.push(spec.slice(start));
    return parts;
}

export function hasKey(key: string): boolean {
    return key in fr;
}
