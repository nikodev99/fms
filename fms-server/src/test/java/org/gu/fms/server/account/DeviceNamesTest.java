package org.gu.fms.server.account;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeviceNamesTest {

    @Test
    void browsersAndSystemsAreNamedCoarsely() {
        assertEquals("Chrome · Windows", DeviceNames.describe(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"));
        assertEquals("Edge · Windows", DeviceNames.describe(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36 Edg/131.0"));
        assertEquals("Safari · iPhone", DeviceNames.describe(
                "Mozilla/5.0 (iPhone; CPU iPhone OS 18_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Mobile/15E148 Safari/604.1"));
        assertEquals("Chrome · Android", DeviceNames.describe(
                "Mozilla/5.0 (Linux; Android 14; SM-A546B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"));
        assertEquals("Firefox · macOS", DeviceNames.describe(
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 14.6; rv:132.0) Gecko/20100101 Firefox/132.0"));
        assertEquals("Samsung Internet · Android", DeviceNames.describe(
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) SamsungBrowser/26.0 Chrome/122.0 Mobile Safari/537.36"));
        assertEquals("Application mobile", DeviceNames.describe("okhttp/4.12.0"));
    }

    @Test
    void aMissingHeaderIsAnUnknownDevice() {
        assertEquals("Appareil inconnu", DeviceNames.describe(null));
        assertEquals("Appareil inconnu", DeviceNames.describe("  "));
    }
}
