package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AcademicResourceRequests {

    private AcademicResourceRequests() {
    }

    public record CreateResourceRequest(
            @NotBlank(message = "resourceCode 不能为空") @Size(max = 64) String resourceCode,
            @NotBlank(message = "名称不能为空") @Size(max = 128) String name,
            @Size(max = 512) String repoUrl) {
    }

    public record AddVersionRequest(
            @NotBlank(message = "资料清单不能为空") @Size(max = 2000) String checklist,
            @Size(max = 512) String fileRefIds) {
    }

    public record DeliverRequest(
            @NotBlank(message = "resourceVersionId 不能为空") String resourceVersionId,
            @NotBlank(message = "classId 不能为空") String classId,
            @NotBlank(message = "teacherId 不能为空") String teacherId,
            String courseVersionId,
            String outlineItemId) {
    }
}
