import dayjs, { type Dayjs } from "dayjs";
import { DatePicker } from "antd";
import { API_DATE_FORMAT, DATE_FORMAT } from "@/lib/format.ts";
import { t } from "@/i18n/t.ts";

export interface PeriodValue {
    from: string;
    to: string;
}

/** Today, ISO. */
export function today(): string {
    return dayjs().format(API_DATE_FORMAT);
}

export function thisMonth(): PeriodValue {
    return { from: dayjs().startOf("month").format(API_DATE_FORMAT), to: dayjs().endOf("month").format(API_DATE_FORMAT) };
}

export function todayOnly(): PeriodValue {
    return { from: today(), to: today() };
}

const presets = (): { label: string; value: [Dayjs, Dayjs] }[] => [
    { label: t("period.today"), value: [dayjs(), dayjs()] },
    { label: t("period.yesterday"), value: [dayjs().subtract(1, "day"), dayjs().subtract(1, "day")] },
    { label: t("period.thisWeek"), value: [dayjs().startOf("week"), dayjs().endOf("week")] },
    { label: t("period.thisMonth"), value: [dayjs().startOf("month"), dayjs().endOf("month")] },
    {
        label: t("period.lastMonth"),
        value: [dayjs().subtract(1, "month").startOf("month"), dayjs().subtract(1, "month").endOf("month")],
    },
];

/** Period of a list (both days included), with the usual shortcuts. */
export function PeriodPicker({ value, onChange }: { value: PeriodValue; onChange: (v: PeriodValue) => void }) {
    return (
        <DatePicker.RangePicker
            value={[dayjs(value.from), dayjs(value.to)]}
            format={DATE_FORMAT}
            allowClear={false}
            presets={presets()}
            onChange={(range) => {
                if (range?.[0] && range[1]) {
                    onChange({ from: range[0].format(API_DATE_FORMAT), to: range[1].format(API_DATE_FORMAT) });
                }
            }}
        />
    );
}
