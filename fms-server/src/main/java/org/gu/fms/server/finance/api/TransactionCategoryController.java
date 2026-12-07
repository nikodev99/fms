package org.gu.fms.server.finance.api;

import org.gu.fms.server.finance.TransactionCategoryService;
import org.gu.fms.server.platform.crud.DeletableReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings › Finances › Transaction categories. */
@RestController
@RequestMapping("/api/transaction-categories")
public class TransactionCategoryController
        extends DeletableReferenceController<TransactionCategoryRequest, TransactionCategoryView> {

    private final TransactionCategoryService categories;

    public TransactionCategoryController(TransactionCategoryService categories) {
        this.categories = categories;
    }

    @Override
    protected ReferenceService<?, ?, TransactionCategoryRequest, TransactionCategoryView> service() {
        return categories;
    }

    @Override
    protected long idOf(TransactionCategoryView view) {
        return view.id();
    }
}
