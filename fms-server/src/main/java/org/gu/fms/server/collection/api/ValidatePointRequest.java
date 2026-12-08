package org.gu.fms.server.collection.api;

import org.gu.fms.domain.collection.DaySituation;

import java.time.LocalDate;
import java.util.List;

/**
 * Body of POST /api/daily-points: validates the drivers of the day not pointed yet. A driver absent from
 * {@code decisions} is pointed in the NORMAL situation.
 */
public record ValidatePointRequest(LocalDate date, List<Decision> decisions) {

    /** EXEMPT: nothing expected from him that day (breakdown, rest granted…), with a reason. */
    public record Decision(Long driverId, DaySituation situation, String reason) {
    }
}
