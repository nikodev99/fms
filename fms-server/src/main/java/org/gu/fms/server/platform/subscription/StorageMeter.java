package org.gu.fms.server.platform.subscription;

import com.globalunderscore.subscription.core.model.LimitKey;
import com.globalunderscore.subscription.core.model.SubscriberId;
import com.globalunderscore.subscription.core.spi.UsageMeter;
import org.gu.fms.server.platform.files.StoredFileRepository;
import org.springframework.stereotype.Component;

/**
 * Usage of the "storage_mb" plan limit (1 GB Basic, 10 GB Standard, 50 GB Premium): every file the organisation keeps
 * in the database (logo, document attachments), in megabytes rounded up.
 */
@Component
public class StorageMeter implements UsageMeter {

    public static final LimitKey KEY = LimitKey.of("storage_mb");
    private static final long MEGABYTE = 1024L * 1024;

    private final StoredFileRepository files;

    public StorageMeter(StoredFileRepository files) {
        this.files = files;
    }

    @Override
    public LimitKey limitKey() {
        return KEY;
    }

    @Override
    public long currentUsage(SubscriberId subscriberId) {
        return megabytes(files.totalBytes(Long.parseLong(subscriberId.value())));
    }

    /** Megabytes a new file of {@code bytes} adds to the usage (0 when it fits in the megabyte already started). */
    public long additionalMegabytes(long organisationId, long bytes) {
        long used = files.totalBytes(organisationId);
        return megabytes(used + bytes) - megabytes(used);
    }

    static long megabytes(long bytes) {
        return (bytes + MEGABYTE - 1) / MEGABYTE;
    }
}
