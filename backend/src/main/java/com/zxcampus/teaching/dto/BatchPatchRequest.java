package com.zxcampus.teaching.dto;

/**
 * 乙02：修改批次。草稿可改内容与期限；已发布只允许改期限，且必须写明原因并写更正日志。
 * version 为读取时的乐观锁版本，冲突返回 409。
 */
public record BatchPatchRequest(
        String title,
        String taskDescription,
        String evaluationCriteria,
        String referenceRepoUrl,
        String independentNote,
        String dueAt,
        String reason,
        Integer version) {
}
