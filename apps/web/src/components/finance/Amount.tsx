import { Typography } from "antd";
import { formatMoney } from "@/lib/format.ts";

/** An amount: green for an inflow or a positive difference, red for an outflow or a shortage. */
export function Amount({ value, currency, signed, strike }: {
    value: number;
    currency: string;
    /** Shows the sign and colours it (differences, inflows / outflows). */
    signed?: boolean;
    strike?: boolean;
}) {
    if (!signed) {
        return <Typography.Text delete={strike}>{formatMoney(value, currency)}</Typography.Text>;
    }
    const type = value > 0 ? "success" : value < 0 ? "danger" : undefined;
    return (
        <Typography.Text type={type} delete={strike} className="fms-amount">
            {value > 0 ? "+" : value < 0 ? "−" : ""}{formatMoney(Math.abs(value), currency)}
        </Typography.Text>
    );
}
