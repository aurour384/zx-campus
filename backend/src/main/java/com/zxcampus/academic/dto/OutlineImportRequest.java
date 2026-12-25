package com.zxcampus.academic.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/** 批量导入课题：只读取课程目录字段，忽略原表的负责人、时间与执行进度等列。 */
public record OutlineImportRequest(@NotEmpty(message = "导入行不能为空") List<@Valid OutlineImportRow> rows) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record OutlineImportRow(
            @NotBlank(message = "level 不能为空") String level,
            String parentId,
            String parentName,
            @NotBlank(message = "目录名称不能为空") @Size(max = 128) String name,
            @Size(max = 255) String coreTechnology,
            @NotNull(message = "标准课时不能为空") @Min(value = 1, message = "标准课时必须为正整数") Integer standardHours,
            Integer sortOrder,
            Boolean aiReviewed) {
    }
}
