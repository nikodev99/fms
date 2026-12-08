package org.gu.fms.server.settings;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.allocation.AllocationRuleRepository;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.org.OrganizationRepository;
import org.gu.fms.server.org.OrganizationService;
import org.gu.fms.server.platform.audit.AuditLog;
import org.gu.fms.server.platform.error.StaleDataException;
import org.gu.fms.server.settings.api.RegionalForm;
import org.gu.fms.server.tenant.NoTenantException;
import org.gu.fms.server.vehicle.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Settings › Region (desktop RegionalService): country, currency and time zone of the organisation. On the SaaS a
 * change applies at once (no restart). The currency is frozen as soon as an amount is recorded: amounts are stored in
 * minor units, and going from XAF (0 decimals) to EUR (2 decimals) would silently divide them all by 100.
 */
@Service
@Transactional(readOnly = true)
public class RegionalService {

    /** Same choices as the desktop: CFA francs (BEAC, BCEAO), euro, US dollar. */
    public static final List<CurrencyUnit> CURRENCIES = List.of(CurrencyUnit.XAF, new CurrencyUnit("XOF", 0),
            new CurrencyUnit("EUR", 2), new CurrencyUnit("USD", 2));

    /** CEMAC countries (same currency, same OHADA / SYSCOHADA framework), ISO 3166-1 alpha-2. */
    public static final List<String> COUNTRIES = List.of("CG", "CM", "GA", "TD", "CF", "GQ");

    private final OrganizationService organisations;
    private final OrganizationRepository organisationRepository;
    private final SettingsAccess access;
    private final SettingsStore store;
    private final VehicleRepository vehicles;
    private final AllocationRuleRepository allocations;
    private final RecordedAmounts recorded;
    private final AuditLog audit;
    private final Clock clock;

    public RegionalService(OrganizationService organisations, OrganizationRepository organisationRepository,
                           SettingsAccess access, SettingsStore store, VehicleRepository vehicles,
                           AllocationRuleRepository allocations, RecordedAmounts recorded, AuditLog audit,
                           Clock clock) {
        this.recorded = recorded;
        this.organisations = organisations;
        this.organisationRepository = organisationRepository;
        this.access = access;
        this.store = store;
        this.vehicles = vehicles;
        this.allocations = allocations;
        this.audit = audit;
        this.clock = clock;
    }

    public RegionalForm get() {
        return view(organisations.current());
    }

    /**
     * True when an amount is recorded: vehicle price or threshold, provision in an amount, default repair threshold
     * (desktop rule, plus the default threshold), and the amounts of the modules ({@link RecordedAmounts}: drivers,
     * assignments, interventions, treasury). The delivered legal amounts (contribution ceilings, ITS scale) are XAF
     * values of the Congo and do not count.
     */
    public boolean currencyLocked(OrganizationEntity org) {
        long id = org.getId();
        return vehicles.existsByOrganisationIdAndPurchasePriceIsNotNull(id)
                || vehicles.existsByOrganisationIdAndRepairThresholdIsNotNull(id)
                || allocations.existsByOrganisationIdAndAmountIsNotNull(id)
                || recorded.any(org)
                || store.read(id, List.of(FleetPreferencesService.REPAIR_THRESHOLD))
                .get(FleetPreferencesService.REPAIR_THRESHOLD) != null;
    }

    @Transactional
    public RegionalForm save(RegionalForm form) {
        access.requireEdit(SettingsSection.REGIONAL);
        OrganizationEntity org = organisationRepository.lockById(organisations.current().getId())
                .orElseThrow(NoTenantException::new);
        if (form.version() == null || form.version() != org.getVersion()) {
            throw new StaleDataException("organisation", org.getId(), form.version() == null ? -1 : form.version());
        }
        List<FieldError> errors = new ArrayList<>();
        if (form.country() == null || !COUNTRIES.contains(form.country())) {
            errors.add(FieldError.of("country", "validation.required"));
        }
        Optional<CurrencyUnit> currency = CURRENCIES.stream().filter(c -> c.code().equals(form.currency())).findFirst();
        if (currency.isEmpty()) {
            errors.add(FieldError.of("currency", "validation.required"));
        } else if (!currency.get().equals(org.currencyUnit()) && currencyLocked(org)) {
            errors.add(FieldError.of("currency", "regional.currency.locked"));
        }
        ZoneId zone = zone(form.timeZone());
        if (zone == null) {
            errors.add(FieldError.of("timeZone", "validation.required"));
        }
        ValidationException.throwIfAny(errors);

        Map<String, Object> before = snapshot(org);
        org.changeRegion(form.country(), currency.get(), zone, clock.instant());
        organisationRepository.saveAndFlush(org);
        Map<String, Object> after = snapshot(org);
        if (!Objects.equals(before, after)) {
            audit.updated("organisation", org.getId(), before, after, "regional");
        }
        return view(org);
    }

    private RegionalForm view(OrganizationEntity org) {
        return new RegionalForm(org.getVersion(), org.getCountry(), org.getCurrency(), org.getTimeZone(),
                org.getCurrencyDigits(), currencyLocked(org), COUNTRIES,
                CURRENCIES.stream().map(c -> new RegionalForm.CurrencyOption(c.code(), c.fractionDigits())).toList());
    }

    private static ZoneId zone(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        try {
            return ZoneId.of(id);
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static Map<String, Object> snapshot(OrganizationEntity org) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("country", org.getCountry());
        m.put("currency", org.getCurrency());
        m.put("currencyDigits", org.getCurrencyDigits());
        m.put("timeZone", org.getTimeZone());
        return m;
    }
}
