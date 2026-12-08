package org.gu.fms.server.doc.api;

import jakarta.servlet.http.HttpServletRequest;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.domain.document.DocumentType;
import org.gu.fms.server.doc.ComplianceService;
import org.gu.fms.server.doc.DocumentService;
import org.gu.fms.server.platform.files.StoredFileEntity;
import org.gu.fms.server.platform.files.StoredFiles;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Documents of vehicles and drivers and their files. Files are sent as the raw body (Content-Type application/pdf,
 * image/png or image/jpeg; the format is checked on the bytes) and read back through this API only (an access token
 * is required, like every /api call): there is no public URL.
 */
@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final DocumentService documents;
    private final ComplianceService compliance;

    public DocumentController(DocumentService documents, ComplianceService compliance) {
        this.documents = documents;
        this.compliance = compliance;
    }

    @GetMapping("/compliance")
    public List<ComplianceRowView> compliance() {
        return compliance.rows();
    }

    /** History of an owner for a type, newest first. */
    @GetMapping
    public List<DocumentView> history(@RequestParam DocumentType.DocumentSubject subject, @RequestParam long ownerId,
                                      @RequestParam long typeId) {
        return documents.history(subject, ownerId, typeId);
    }

    @PostMapping
    public ResponseEntity<DocumentView> create(@RequestBody DocumentRequest request) {
        DocumentView created = documents.create(request);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping("/{id}")
    public DocumentView update(@PathVariable long id, @RequestBody DocumentRequest request) {
        return documents.update(id, request);
    }

    @PostMapping("/{id}/renew")
    public DocumentView renew(@PathVariable long id, @RequestBody DocumentRequest request) {
        return documents.renew(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id, @RequestParam Long version) {
        documents.delete(id, version);
        return ResponseEntity.noContent().build();
    }

    /** Adds one file; reads at most 10 MB + 1 byte, so an oversized body is refused without being loaded whole. */
    @PostMapping(value = "/{id}/files",
            consumes = {MediaType.APPLICATION_PDF_VALUE, MediaType.IMAGE_PNG_VALUE, MediaType.IMAGE_JPEG_VALUE})
    public DocumentView attach(@PathVariable long id, @RequestParam String name, HttpServletRequest request)
            throws IOException {
        byte[] content;
        try (InputStream in = request.getInputStream()) {
            content = in.readNBytes(StoredFiles.MAX_BYTES + 1);
        }
        if (content.length > StoredFiles.MAX_BYTES) {
            throw ValidationException.of(FieldError.of(null, "file.tooLarge", name, StoredFiles.MAX_BYTES / (1024 * 1024)));
        }
        return documents.attach(id, name, content);
    }

    @GetMapping("/files/{fileId}")
    public ResponseEntity<byte[]> file(@PathVariable long fileId) {
        StoredFileEntity file = documents.content(fileId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(file.getName(), StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header("X-Content-Type-Options", "nosniff")
                .body(file.getContent());
    }

    @DeleteMapping("/files/{fileId}")
    public DocumentView detach(@PathVariable long fileId) {
        return documents.detach(fileId);
    }
}
