package com.zxcampus.academic.dto;

/** 甲07：人工核对结果；canPublish 为 true 表示已存在经核对的 LESSON，可整稿发布。 */
public record DraftReviewView(
        String courseVersionId,
        int reviewedCount,
        int unreviewedCount,
        boolean canPublish) {
}
