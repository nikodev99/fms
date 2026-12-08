package org.gu.fms.server.collection.api;

import org.gu.fms.server.collection.CollectionService;
import org.gu.fms.server.finance.api.ReasonRequest;
import org.gu.fms.server.platform.crud.Inputs;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/**
 * Driver collections. No DELETE: a collection is cancelled by a credit note (instructions §4.3); a PUT is only
 * possible for today's collection before the daily point and the closing.
 */
@RestController
@RequestMapping("/api/collections")
public class CollectionController {

    private final CollectionService collections;

    public CollectionController(CollectionService collections) {
        this.collections = collections;
    }

    @GetMapping
    public CollectionsView list(@RequestParam String from, @RequestParam String to,
                                @RequestParam(required = false) Long driverId) {
        return collections.list(Inputs.date("from", from), Inputs.date("to", to), driverId);
    }

    @PostMapping
    public ResponseEntity<CollectionView> create(@RequestBody CollectionRequest request) {
        return ResponseEntity.status(201).body(collections.create(request));
    }

    @PutMapping("/{id}")
    public CollectionView update(@PathVariable long id, @RequestBody CollectionRequest request) {
        return collections.update(id, request);
    }

    @PostMapping("/{id}/credit-note")
    public CollectionView creditNote(@PathVariable long id, @RequestBody ReasonRequest request) {
        return collections.creditNote(id, request.reason());
    }
}
