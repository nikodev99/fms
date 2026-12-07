package org.gu.fms.server.platform.crud;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Adds {@code DELETE /{id}?version=n}: 204, or 422 {@code reference.inUse} / {@code reference.systemLocked}.
 * For the lists the desktop lets users delete (categories, document types, maintenance types).
 */
public abstract class DeletableReferenceController<R extends VersionedRequest, V> extends ReferenceController<R, V> {

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id, @RequestParam(required = false) Long version) {
        service().delete(id, version);
        return ResponseEntity.noContent().build();
    }
}
