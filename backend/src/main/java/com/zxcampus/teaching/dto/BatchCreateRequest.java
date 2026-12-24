package com.zxcampus.teaching.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/**
 * 乙02：创建草稿批次。scopeType 为 WHOLE_CLASS / PART_SELECTION / SINGLE_STUDENT，
 * 接收名单可以为空（草稿），发布时再校验空名单与越班。
 */
public record BatchCreateRequest(
        @NotBlank String classId,
        String courseVersionId,
        String sessionId,
        @NotBlank String title,
        @NotBlank String taskDescription,
        String evaluationCriteria,
        String referenceRepoUrl,
        String referenceMaterial,
        String independentNote,
        @NotBlank String scopeType,
        @NotBlank String dueAt,
        @NotEmpty List<@Valid Item> items,
        List<String> receiverStudentIds) {

    public record Item(
            @NotBlank String itemCode,
            @NotBlank String itemName,
            @NotBlank String itemType,
            Boolean required,
            Integer sortNo,
            String remark) {
    }
}
