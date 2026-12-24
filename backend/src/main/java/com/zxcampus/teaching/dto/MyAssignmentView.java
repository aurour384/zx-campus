package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;
import java.util.List;

/** 学生待交列表：只含 PUBLISHED 的批次与本人提交状态，草稿不出现。 */
public record MyAssignmentView(
        String batchId,
        String batchNo,
        String title,
        String taskDescription,
        String scopeType,
        OffsetDateTime dueAt,
        OffsetDateTime publishedAt,
        String mySubmissionStatus,
        Integer myVersionNo,
        List<Item> items) {

    public record Item(
            String batchItemId,
            String itemCode,
            String itemName,
            String itemType,
            boolean required,
            String remark) {
    }
}
