package org.gu.fms.server.platform.files;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Attachments: the format comes from the bytes, the stored name from the format (desktop FileStore rules). */
class StoredFilesTest {

    private static final byte[] PDF = "%PDF-1.7\n...".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0};

    @Test
    void recognisesPdfPngAndJpegByTheirBytes() {
        assertEquals(Optional.of(FileKind.PDF), FileKind.detect(PDF));
        assertEquals(Optional.of(FileKind.PNG), FileKind.detect(PNG));
        assertEquals(Optional.of(FileKind.JPEG), FileKind.detect(JPEG));
    }

    @Test
    void refusesAnythingElse() {
        assertEquals(Optional.empty(), FileKind.detect("GIF89a".getBytes(StandardCharsets.US_ASCII)));
        assertEquals(Optional.empty(), FileKind.detect("%PD".getBytes(StandardCharsets.US_ASCII)));
        assertEquals(Optional.empty(), FileKind.detect(new byte[0]));
        assertEquals(Optional.empty(), FileKind.detect(null));
    }

    @Test
    void nameKeepsItsStemAndTakesTheExtensionOfTheContent() {
        assertEquals("assurance 2027.pdf", StoredFiles.cleanName("C:\\scans\\assurance 2027.PDF", FileKind.PDF));
        assertEquals("permis.png", StoredFiles.cleanName("/tmp/permis.jpg", FileKind.PNG));
        assertEquals("photo.jpeg", StoredFiles.cleanName("photo.JPEG", FileKind.JPEG));
        assertEquals("carte grise.jpg", StoredFiles.cleanName("carte grise", FileKind.JPEG));
        assertEquals("document.pdf", StoredFiles.cleanName("  ", FileKind.PDF));
        assertEquals("document.pdf", StoredFiles.cleanName(null, FileKind.PDF));
    }

    @Test
    void nameIsBounded() {
        String name = StoredFiles.cleanName("a".repeat(300) + ".pdf", FileKind.PDF);
        assertEquals(StoredFiles.NAME_MAX, name.length());
        assertEquals(true, name.endsWith(".pdf"));
    }

    @Test
    void fingerprintIsTheSha256InHex() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", StoredFiles.sha256(new byte[0]));
    }
}
