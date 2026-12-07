package org.gu.fms.server.finance;

import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.finance.CategoryRules;
import org.gu.fms.domain.finance.TransactionCategory;
import org.gu.fms.domain.money.CurrencyUnit;
import org.gu.fms.server.finance.api.TransactionCategoryRequest;
import org.gu.fms.server.finance.api.TransactionCategoryView;
import org.gu.fms.server.org.OrganizationEntity;
import org.gu.fms.server.platform.crud.CrudContext;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.gu.fms.server.platform.crud.TenantRepository;
import org.gu.fms.server.settings.SettingsSection;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Transaction categories (Settings › Finances), same rules as the desktop CategoryService: system categories are
 * fed by the modules and fully locked; the others are editable, and deletable while no transaction uses them.
 */
@Service
@Transactional(readOnly = true)
public class TransactionCategoryService extends ReferenceService<TransactionCategory, TransactionCategoryEntity,
        TransactionCategoryRequest, TransactionCategoryView> {

    private final TransactionCategoryRepository categories;

    public TransactionCategoryService(CrudContext ctx, TransactionCategoryRepository categories) {
        super(ctx);
        this.categories = categories;
    }

    @Override
    protected String auditType() {
        return "transaction_category";
    }

    @Override
    protected SettingsSection section() {
        return SettingsSection.TRANSACTION_CATEGORIES;
    }

    @Override
    protected TenantRepository<TransactionCategoryEntity> repository() {
        return categories;
    }

    @Override
    protected List<TransactionCategoryEntity> findAll(long organisationId) {
        return categories.findByOrganisationIdOrderByDirectionAscSystemDescNameAsc(organisationId);
    }

    /**
     * A request never creates a system category: code and system flag are not part of the body. Missing direction or
     * nature (the record requires both) become field errors.
     */
    @Override
    protected TransactionCategory toDomain(TransactionCategoryRequest r, Long id, long version, CurrencyUnit currency) {
        List<FieldError> missing = new ArrayList<>();
        if (r.direction() == null) {
            missing.add(FieldError.of("direction", "validation.required"));
        }
        if (r.nature() == null) {
            missing.add(FieldError.of("nature", "validation.required"));
        }
        ValidationException.throwIfAny(missing);
        return new TransactionCategory(id, version, null, r.name(), r.direction(), r.nature(),
                r.directEntry() == null || r.directEntry(), Boolean.TRUE.equals(r.requiresVehicle()), false,
                r.active() == null || r.active());
    }

    @Override
    protected TransactionCategory normalize(TransactionCategory c) {
        return CategoryRules.normalize(c);
    }

    @Override
    protected List<FieldError> validate(TransactionCategory c, OrganizationEntity org) {
        return CategoryRules.validate(c);
    }

    @Override
    protected boolean isSystem(TransactionCategory c) {
        return c.system();
    }

    @Override
    protected void check(OrganizationEntity org, TransactionCategory c, TransactionCategory before,
                         List<FieldError> errors) {
        if (c.name() != null) {
            boolean taken = c.id() == null
                    ? categories.existsByOrganisationIdAndNameIgnoreCase(org.getId(), c.name())
                    : categories.existsByOrganisationIdAndNameIgnoreCaseAndIdNot(org.getId(), c.name(), c.id());
            if (taken) {
                errors.add(FieldError.of("name", "txCategory.name.taken"));
            }
        }
        if (before != null) {
            errors.addAll(CategoryRules.validateChange(before, c, used(before)));
        }
    }

    /**
     * True when a transaction uses the category: its direction and nature are then frozen. The ledger
     * (financial_transaction) comes with the Transactions module; until then no category is used.
     */
    private boolean used(TransactionCategory category) {
        return false;
    }

    @Override
    protected FieldError uniqueViolation(TransactionCategory c, String databaseMessage) {
        return databaseMessage.contains("transaction_category_name_uq")
                ? FieldError.of("name", "txCategory.name.taken") : null;
    }

    @Override
    protected TransactionCategoryEntity newEntity(long organisationId, Instant now) {
        return new TransactionCategoryEntity(organisationId, now);
    }

    @Override
    protected TransactionCategoryView view(TransactionCategoryEntity e, OrganizationEntity org) {
        return new TransactionCategoryView(e.getId(), e.getVersion(), e.getCode(), e.getName(), e.getDirection(),
                e.getNature(), e.isDirectEntry(), e.isRequiresVehicle(), e.isSystem(), e.isActive(), used(e.toDomain(org.currencyUnit())));
    }
}
