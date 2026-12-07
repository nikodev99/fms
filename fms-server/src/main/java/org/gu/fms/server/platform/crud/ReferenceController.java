package org.gu.fms.server.platform.crud;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

/**
 * REST endpoints of a {@link ReferenceService}: GET (list), GET /{id}, POST (201), PUT /{id} with the loaded
 * {@code version}. Subclasses carry {@code @RestController} and {@code @RequestMapping}; those whose items can be
 * deleted extend {@link DeletableReferenceController}.
 */
public abstract class ReferenceController<R extends VersionedRequest, V> {

    protected abstract ReferenceService<?, ?, R, V> service();

    /** Id of a created item, for the Location header. */
    protected abstract long idOf(V view);

    @GetMapping
    public List<V> list() {
        return service().list();
    }

    @GetMapping("/{id}")
    public V get(@PathVariable long id) {
        return service().get(id);
    }

    @PostMapping
    public ResponseEntity<V> create(@RequestBody R request) {
        V created = service().create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(idOf(created)).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public V update(@PathVariable long id, @RequestBody R request) {
        return service().update(id, request);
    }
}
