import { InputNumber } from "antd";
import { useSession } from "../lib/session";

/** Groups of thousands as on the desktop: 1 500 000. */
const groupFormatter = (value: number | string | undefined) => {
    if (value === undefined || value === "") {
        return "";
    }
    const [int, dec] = String(value).split(".");
    const grouped = new Intl.NumberFormat("fr-FR").format(Number(int));
    return dec === undefined ? grouped : `${grouped},${dec}`;
};

const groupParser = (value: string | undefined) => {
    const cleaned = (value ?? "").replace(/[\s  ]/g, "").replace(",", ".").replace(/[^\d.]/g, "");
    return cleaned === "" ? (null as unknown as number) : Number(cleaned);
};

/** "FCFA" for the CFA francs, the ISO code otherwise. */
export function currencyLabel(code: string): string {
    return code === "XAF" || code === "XOF" ? "FCFA" : code;
}

/** Minor units (API) → major units (screen). XAF has 0 decimals: unchanged. */
export function toMajor(minor: number | null | undefined, digits: number): number | null {
    if (minor === null || minor === undefined) {
        return null;
    }
    return digits === 0 ? minor : minor / 10 ** digits;
}

/** Major units (screen) → minor units (API), rounded to the currency precision. */
export function toMinor(major: number | null | undefined, digits: number): number | null {
    if (major === null || major === undefined || Number.isNaN(major)) {
        return null;
    }
    return Math.round(major * 10 ** digits);
}

interface NumberProps {
    value: number | null | undefined;
    onChange: (value: number | null) => void;
    onBlur?: () => void;
    disabled?: boolean;
    id?: string;
}

/**
 * Amount in the organisation currency. The value exchanged with the form is in MINOR units (as the API), the input
 * shows major units with the currency precision.
 */
export function MoneyInput({ value, onChange, onBlur, disabled, id, min = 0 }: NumberProps & { min?: number }) {
    const { me } = useSession();
    const currency = me?.organisation.currency ?? "XAF";
    const digits = me?.organisation.currencyDigits ?? 0;
    return (
        <InputNumber<number>
            id={id}
            value={toMajor(value, digits)}
            onChange={(v) => onChange(toMinor(v, digits))}
            onBlur={onBlur}
            disabled={disabled}
            min={min}
            precision={digits}
            formatter={groupFormatter}
            parser={groupParser}
            suffix={currencyLabel(currency)}
            style={{ width: "100%" }}
        />
    );
}

/** Percentage 0–100, two decimals at most (Percent of the domain), shown "15,5 %". */
export function PercentInput({ value, onChange, onBlur, disabled, id }: NumberProps) {
    return (
        <InputNumber<number>
            id={id}
            value={value ?? null}
            onChange={(v) => onChange(v === null || v === undefined ? null : Math.round(v * 100) / 100)}
            onBlur={onBlur}
            disabled={disabled}
            min={0}
            max={100}
            step={1}
            decimalSeparator=","
            suffix="%"
            style={{ width: "100%" }}
        />
    );
}

/** Whole number (days, km), with an optional unit. */
export function IntegerInput({ value, onChange, onBlur, disabled, id, unit, min = 0, max }:
                                 NumberProps & { unit?: string; min?: number; max?: number }) {
    return (
        <InputNumber<number>
            id={id}
            value={value ?? null}
            onChange={(v) => onChange(v ?? null)}
            onBlur={onBlur}
            disabled={disabled}
            min={min}
            max={max}
            precision={0}
            formatter={groupFormatter}
            parser={groupParser}
            suffix={unit}
            style={{ width: "100%" }}
        />
    );
}
