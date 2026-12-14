import dayjs from "dayjs";

/** "2027-03" → "mars 2027". */
export function monthLabel(month: string): string {
    return dayjs(`${month}-01`).format("MMM YYYY");
}
