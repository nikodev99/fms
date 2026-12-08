package org.gu.fms.server.platform.files;

import java.util.Optional;

/**
 * Formats accepted for a document attachment, recognised by their first bytes (the declared Content-Type is not
 * trusted). Same formats as the desktop's FileKind: PDF, PNG, JPEG.
 */
public enum FileKind {
    PDF("application/pdf", "pdf"),
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg");

    private final String contentType;
    private final String extension;

    FileKind(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    public static Optional<FileKind> detect(byte[] content) {
        if (content == null) {
            return Optional.empty();
        }
        if (content.length >= 5 && content[0] == '%' && content[1] == 'P' && content[2] == 'D' && content[3] == 'F'
                && content[4] == '-') {
            return Optional.of(PDF);
        }
        return ImageKind.detect(content).map(k -> k == ImageKind.PNG ? PNG : JPEG);
    }
}
