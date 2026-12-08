package org.gu.fms.server.platform.subscription;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Storage is counted in megabytes, rounded up: a started megabyte counts. */
class StorageMeterTest {

    private static final long MB = 1024L * 1024;

    @Test
    void roundsUpToTheMegabyte() {
        assertEquals(0, StorageMeter.megabytes(0));
        assertEquals(1, StorageMeter.megabytes(1));
        assertEquals(1, StorageMeter.megabytes(MB));
        assertEquals(2, StorageMeter.megabytes(MB + 1));
        assertEquals(1024, StorageMeter.megabytes(1024 * MB));
    }
}
