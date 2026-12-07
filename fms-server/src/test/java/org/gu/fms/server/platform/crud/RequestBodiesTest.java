package org.gu.fms.server.platform.crud;

import org.gu.fms.server.allocation.api.AllocationRuleRequest;
import org.gu.fms.server.doc.api.DocumentTypeRequest;
import org.gu.fms.server.finance.api.TransactionCategoryRequest;
import org.gu.fms.server.main.api.MaintenanceTypeRequest;
import org.gu.fms.server.payroll.api.ItsBandRequest;
import org.gu.fms.server.payroll.api.PayrollContributionRequest;
import org.gu.fms.server.settings.api.*;
import org.gu.fms.server.vehicle.api.VehicleCategoryRequest;
import org.gu.fms.server.vehicle.api.VehicleRequest;
import org.junit.jupiter.api.Test;

import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Jackson 3 (Spring Boot 4) refuses a missing or null value for a primitive (FAIL_ON_NULL_FOR_PRIMITIVES is on by
 * default): a PUT that leaves out a display-only field such as {@code minMinutes} then answers 400
 * {@code malformed_request}. The settings forms and reference requests therefore use boxed types only.
 */
class RequestBodiesTest {

    private static final List<Class<?>> BODIES = List.of(
            SecurityPolicyForm.class, CompanyForm.class, RegionalForm.class, OperationsForm.class,
            ItsSettingsForm.class, CollectionPolicyForm.class, RecoveryPolicyForm.class, FleetPreferencesForm.class,
            DocumentTypeRequest.class, TransactionCategoryRequest.class, MaintenanceTypeRequest.class,
            VehicleCategoryRequest.class, VehicleRequest.class, ItsBandRequest.class, PayrollContributionRequest.class,
            AllocationRuleRequest.class);

    @Test
    void requestBodiesHaveNoPrimitiveComponents() {
        List<String> primitives = new ArrayList<>();
        for (Class<?> body : BODIES) {
            for (RecordComponent c : body.getRecordComponents()) {
                if (c.getType().isPrimitive()) {
                    primitives.add(body.getSimpleName() + "." + c.getName());
                }
            }
        }
        assertEquals(List.of(), primitives);
    }
}
