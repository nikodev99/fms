package org.gu.fms.server.doc.api;

import org.gu.fms.server.doc.DocumentTypeService;
import org.gu.fms.server.platform.crud.DeletableReferenceController;
import org.gu.fms.server.platform.crud.ReferenceService;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Settings › Fleet › Document types. Deletable while no document uses them. */
@RestController
@RequestMapping("/api/document-types")
public class DocumentTypeController extends DeletableReferenceController<DocumentTypeRequest, DocumentTypeView> {

    private final DocumentTypeService types;

    public DocumentTypeController(DocumentTypeService types) {
        this.types = types;
    }

    @Override
    protected ReferenceService<?, ?, DocumentTypeRequest, DocumentTypeView> service() {
        return types;
    }

    @Override
    protected long idOf(DocumentTypeView view) {
        return view.id();
    }
}
