package org.gu.fms.server.platform.files;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImageKindTest {

    @Test
    void recognisesPng() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 13};
        assertEquals(Optional.of(ImageKind.PNG), ImageKind.detect(png));
    }

    @Test
    void recognisesJpeg() {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16};
        assertEquals(Optional.of(ImageKind.JPEG), ImageKind.detect(jpeg));
    }

    @Test
    void refusesAnythingElseWhateverItsName() {
        assertEquals(Optional.empty(), ImageKind.detect("<svg xmlns=\"http://www.w3.org/2000/svg\"/>"
                .getBytes(StandardCharsets.UTF_8)));
        assertEquals(Optional.empty(), ImageKind.detect(new byte[]{(byte) 0x89, 'P'}));
        assertEquals(Optional.empty(), ImageKind.detect(new byte[0]));
        assertEquals(Optional.empty(), ImageKind.detect(null));
    }
}
