package com.zxcampus.platform.support;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

public final class PlatformTime {

    public static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Shanghai");

    private PlatformTime() {
    }

    public static LocalDateTime nowUtc() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    public static OffsetDateTime toView(LocalDateTime utc) {
        return utc == null ? null : utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(DISPLAY_ZONE).toOffsetDateTime();
    }
}
