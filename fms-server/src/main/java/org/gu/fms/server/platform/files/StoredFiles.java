package org.gu.fms.server.platform.files;

import com.globalunderscore.subscription.spring.SubscriptionGuard;
import org.gu.fms.domain.common.FieldError;
import org.gu.fms.domain.common.ValidationException;
import org.gu.fms.server.platform.error.NotFoundException;
import org.gu.fms.server.platform.subscription.StorageMeter;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Files kept in the database (document attachments), the SaaS twin of the desktop's FileStore: format checked on the
 * bytes, 10 MB at most, SHA-256 checked again when read, readable only through the application (session and
 * organisation: no public URL). Every new file is counted against the plan's storage limit ({@link StorageMeter}).
 * Called inside the transaction of the operation that links the file.
 */
@Component
public class StoredFiles {

    /** Largest file: 10 MB (a scan or a photo of a document), as on the desktop. */
    public static final int MAX_BYTES = 10 * 1024 * 1024;
    public static final int NAME_MAX = 200;

    private final StoredFileRepository files;
    private final SubscriptionGuard subscription;
    private final StorageMeter storage;
    private final Clock clock;

    public StoredFiles(StoredFileRepository files, SubscriptionGuard subscription, StorageMeter storage, Clock clock) {
        this.files = files;
        this.subscription = subscription;
        this.storage = storage;
        this.clock = clock;
    }

    /** Checks and stores a file; 422 (empty, too large, not PDF/PNG/JPEG) or 403 limit_reached (storage of the plan). */
    public StoredFileEntity put(long organisationId, String fileName, byte[] content) {
        String display = fileName == null || fileName.isBlank() ? "fichier" : fileName;
        if (content == null || content.length == 0) {
            throw ValidationException.of(FieldError.of(null, "file.empty", display));
        }
        if (content.length > MAX_BYTES) {
            throw ValidationException.of(FieldError.of(null, "file.tooLarge", display, MAX_BYTES / (1024 * 1024)));
        }
        FileKind kind = FileKind.detect(content)
                .orElseThrow(() -> ValidationException.of(FieldError.of(null, "file.unsupported", display)));
        subscription.ensureWithinLimit(StorageMeter.KEY.value(),
                storage.additionalMegabytes(organisationId, content.length));
        return files.saveAndFlush(new StoredFileEntity(organisationId, cleanName(fileName, kind), kind.contentType(),
                content, sha256(content), clock.instant()));
    }

    /** Content of a file of the organisation, checked against its fingerprint (an altered row is refused). */
    public StoredFileEntity read(long organisationId, long fileId) {
        StoredFileEntity file = files.findByIdAndOrganisationId(fileId, organisationId)
                .orElseThrow(() -> new NotFoundException("stored_file", fileId));
        if (!sha256(file.getContent()).equals(file.getSha256())) {
            throw new IllegalStateException("Stored file altered (fingerprint differs): " + fileId);
        }
        return file;
    }

    public void delete(StoredFileEntity file) {
        files.delete(file);
    }

    /** Name without path, extension matching the content, bounded length (desktop FileStore.cleanName). */
    static String cleanName(String fileName, FileKind kind) {
        String base = fileName == null ? "" : fileName.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1).strip().replaceAll("[\\p{Cntrl}\"]", "");
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        if (stem.isBlank()) {
            stem = "document";
        }
        String extension = "." + kind.extension();
        int max = NAME_MAX - extension.length();
        if (stem.length() > max) {
            stem = stem.substring(0, max);
        }
        String current = dot > 0 ? base.substring(dot).toLowerCase(Locale.ROOT) : "";
        boolean jpeg = kind == FileKind.JPEG && current.equals(".jpeg");
        return stem + (jpeg ? ".jpeg" : extension);
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
