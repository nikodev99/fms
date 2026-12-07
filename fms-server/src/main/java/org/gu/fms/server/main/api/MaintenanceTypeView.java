package org.gu.fms.server.main.api;

import org.gu.fms.domain.maintenance.MaintenanceEvent;

public record MaintenanceTypeView(long id, long version, String name, MaintenanceEvent.MaintenanceKind kind, Long defaultIntervalDays,
                                  Long defaultIntervalKm, boolean active) {
}
