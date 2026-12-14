package org.gu.fms.server.settings.api;

import jakarta.servlet.http.HttpServletRequest;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.planning.PlanningAssumptionsService;
import org.gu.fms.server.planning.api.PlanningAssumptionsForm;
import org.gu.fms.server.platform.files.StoredFileEntity;
import org.gu.fms.server.settings.*;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;

/**
 * Settings stored as forms (GET to read, PUT with the loaded {@code version}). Every member reads; who may change
 * which form is decided by {@link SettingsAccess} (role, subscription, plan features). Reference lists have their own
 * endpoints (/api/vehicle-categories, /api/document-types, /api/maintenance-types, /api/transaction-categories,
 * /api/payroll-contributions, /api/its-bands, /api/allocation-rules).
 */
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsAccess access;
    private final OperationsSettingsService operations;
    private final CompanyService company;
    private final RegionalService regional;
    private final FleetPreferencesService fleet;
    private final CollectionPolicyService collectionPolicy;
    private final ItsSettingsService its;
    private final RecoveryPolicyService recoveries;
    private final SecurityPolicyService security;
    private final FundPolicyService fundPolicy;
    private final PlanningAssumptionsService planning;

    public SettingsController(SettingsAccess access, OperationsSettingsService operations, CompanyService company,
                              RegionalService regional, FleetPreferencesService fleet,
                              CollectionPolicyService collectionPolicy, ItsSettingsService its,
                              RecoveryPolicyService recoveries, SecurityPolicyService security,
                              FundPolicyService fundPolicy, PlanningAssumptionsService planning) {
        this.access = access;
        this.operations = operations;
        this.company = company;
        this.regional = regional;
        this.fleet = fleet;
        this.collectionPolicy = collectionPolicy;
        this.its = its;
        this.recoveries = recoveries;
        this.security = security;
        this.fundPolicy = fundPolicy;
        this.planning = planning;
    }

    /** What the current user may change, and the plan features of the gated fields (with the plans that have them). */
    @GetMapping("/access")
    public SettingsAccess.AccessView access() {
        return access.view();
    }

    @GetMapping("/operations")
    public OperationsForm operations() {
        return operations.get();
    }

    @PutMapping("/operations")
    public OperationsForm saveOperations(@RequestBody OperationsForm form) {
        return operations.save(form);
    }

    @GetMapping("/company")
    public CompanyForm company() {
        return company.get();
    }

    @PutMapping("/company")
    public CompanyForm saveCompany(@RequestBody CompanyForm form) {
        return company.save(form);
    }

    /** The logo image. Private: an access token is required, like every /api call. */
    @GetMapping("/company/logo")
    public ResponseEntity<byte[]> logo() {
        return company.logo()
                .map(SettingsController::image)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /**
     * New logo: the raw image as the body (Content-Type image/png or image/jpeg; the format is checked on the bytes).
     * Reads at most 2 MB + 1 byte, so an oversized body is refused without being loaded whole.
     */
    @PutMapping(value = "/company/logo", consumes = {MediaType.IMAGE_PNG_VALUE, MediaType.IMAGE_JPEG_VALUE})
    public CompanyForm uploadLogo(HttpServletRequest request) throws IOException {
        byte[] content;
        try (InputStream in = request.getInputStream()) {
            content = in.readNBytes(CompanyService.LOGO_MAX_BYTES + 1);
        }
        if (content.length > CompanyService.LOGO_MAX_BYTES) {
            throw ValidationException.of(FieldError.of(null, "company.logo.tooLarge"));
        }
        return company.replaceLogo(content);
    }

    @DeleteMapping("/company/logo")
    public CompanyForm removeLogo() {
        return company.removeLogo();
    }

    @GetMapping("/regional")
    public RegionalForm regional() {
        return regional.get();
    }

    @PutMapping("/regional")
    public RegionalForm saveRegional(@RequestBody RegionalForm form) {
        return regional.save(form);
    }

    @GetMapping("/fleet")
    public FleetPreferencesForm fleet() {
        return fleet.get();
    }

    @PutMapping("/fleet")
    public FleetPreferencesForm saveFleet(@RequestBody FleetPreferencesForm form) {
        return fleet.save(form);
    }

    @GetMapping("/collection-policy")
    public CollectionPolicyForm collectionPolicy() {
        return collectionPolicy.get();
    }

    @PutMapping("/collection-policy")
    public CollectionPolicyForm saveCollectionPolicy(@RequestBody CollectionPolicyForm form) {
        return collectionPolicy.save(form);
    }

    @GetMapping("/its")
    public ItsSettingsForm its() {
        return its.get();
    }

    @PutMapping("/its")
    public ItsSettingsForm saveIts(@RequestBody ItsSettingsForm form) {
        return its.save(form);
    }

    @GetMapping("/recoveries")
    public RecoveryPolicyForm recoveries() {
        return recoveries.get();
    }

    @PutMapping("/recoveries")
    public RecoveryPolicyForm saveRecoveries(@RequestBody RecoveryPolicyForm form) {
        return recoveries.save(form);
    }

    /** Whether the collections fund the loans (ADR SaaS-013); only the owner changes it. */
    @GetMapping("/funds")
    public FundPolicyForm funds() {
        return fundPolicy.get();
    }

    @PutMapping("/funds")
    public FundPolicyForm saveFunds(@RequestBody FundPolicyForm form) {
        return fundPolicy.save(form);
    }

    /** Assumptions of the Premium scenarios (ADR SaaS-013): owner and accountant, advanced_forecasting to change. */
    @GetMapping("/planning")
    public PlanningAssumptionsForm planning() {
        return planning.get();
    }

    @PutMapping("/planning")
    public PlanningAssumptionsForm savePlanning(@RequestBody PlanningAssumptionsForm form) {
        return planning.save(form);
    }

    /** Sign-out after inactivity, for every member; only the owner changes it. */
    @GetMapping("/security")
    public SecurityPolicyForm security() {
        return security.get();
    }

    @PutMapping("/security")
    public SecurityPolicyForm saveSecurity(@RequestBody SecurityPolicyForm form) {
        return security.save(form);
    }

    private static ResponseEntity<byte[]> image(StoredFileEntity file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.ETAG, '"' + file.getSha256() + '"')
                .header("X-Content-Type-Options", "nosniff")
                .body(file.getContent());
    }
}
