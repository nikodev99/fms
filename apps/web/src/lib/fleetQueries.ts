import type { QueryClient } from "@tanstack/react-query";

/**
 * Everything the alerts, the fleet, the treasury, the payroll, the loans and the dashboard derive from: after a change
 * to vehicles, drivers, assignments, documents, maintenance, the treasury, the payroll, a loan, the funds or the settings they read (start date, alert delays, mandatory
 * document types, collection policy), refetch them so a fixed alert disappears at once instead of at the next
 * 5-minute poll. Only mounted queries refetch.
 */
export async function invalidateFleet(client: QueryClient): Promise<void> {
    await Promise.all([
        "drivers", "assignments", "vehicles", "documents", "maintenance", "alerts",
        "accounts", "transactions", "transfers", "closings", "collections", "daily-points", "calendar", "driver-accounts",
        "payroll", "advances", "loans", "dashboard", "funds", "employees", "reports",
    ].map((key) => client.invalidateQueries({ queryKey: [key] })));
}

/** Same set: a treasury change (collection, transaction, closing, payment…) can fix or raise an alert anywhere. */
export const invalidateTreasury = invalidateFleet;
