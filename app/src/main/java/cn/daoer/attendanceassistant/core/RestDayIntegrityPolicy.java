package cn.daoer.attendanceassistant.core;

import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;

/** Detects parseable truncation or replacement of the persisted rest-day list. */
public final class RestDayIntegrityPolicy {
    private static final String DOMAIN = "attendance-rest-days-v4:";

    private RestDayIntegrityPolicy() {
    }

    public static long checksum(String encodedDates) {
        if (encodedDates == null) {
            throw new IllegalArgumentException("encoded rest dates are required");
        }
        CRC32 crc = new CRC32();
        crc.update((DOMAIN + encodedDates).getBytes(StandardCharsets.UTF_8));
        return crc.getValue();
    }

    public static boolean matches(String encodedDates, long storedChecksum) {
        return encodedDates != null && checksum(encodedDates) == storedChecksum;
    }
}
