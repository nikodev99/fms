import type { QueryClient } from "@tanstack/react-query";

/**
 * Everything the alerts and fleet screens derive from: after a change to vehicles, drivers, assignments, documents,
 * maintenance or the settings they read (start date, alert delays, mandatory document types), refetch them so a
 * fixed alert disappears at once instead of at the next 5-minute poll. Only mounted queries refetch.
 */
export async function invalidateFleet(client: QueryClient): Promise<void> {
    await Promise.all([
        client.invalidateQueries({ queryKey: ["drivers"] }),
        client.invalidateQueries({ queryKey: ["assignments"] }),
        client.invalidateQueries({ queryKey: ["vehicles"] }),
        client.invalidateQueries({ queryKey: ["documents"] }),
        client.invalidateQueries({ queryKey: ["maintenance"] }),
        client.invalidateQueries({ queryKey: ["alerts"] }),
    ]);
}
