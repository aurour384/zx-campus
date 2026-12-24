package com.zxcampus.teaching.support;

import com.zxcampus.common.api.ApiException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * 教学域时间约定：库内统一存 UTC，接口出入参使用含偏移的 ISO 8601（默认按 +08:00 展示）。
 */
public final class TeachingTime {

    public static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Shanghai");

    private TeachingTime() {
    }

    /** 接受带偏移的 ISO 8601；不带偏移时按 +08:00 解释，统一转成 UTC。 */
    public static LocalDateTime parseToUtc(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        try {
            return OffsetDateTime.parse(text).withOffsetSameInstant(ZoneOffset.UTC).toLocalDateTime();
        } catch (DateTimeException ignored) {
            try {
                return LocalDateTime.parse(text).minusHours(8);
            } catch (DateTimeException ex) {
                throw ApiException.badRequest("VALIDATION_ERROR",
                        fieldName + " 必须为 ISO 8601 时间，如 2026-12-24T09:30:00+08:00");
            }
        }
    }

    public static OffsetDateTime toView(LocalDateTime utc) {
        return utc == null ? null : utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(DISPLAY_ZONE).toOffsetDateTime();
    }

    public static String format(LocalDateTime utc) {
        if (utc == null) {
            return null;
        }
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(toView(utc));
    }
}
