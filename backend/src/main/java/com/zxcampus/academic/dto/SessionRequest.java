package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

public record SessionRequest(
        @NotBlank(message = "trainingPlanId 不能为空") String trainingPlanId,
        @NotBlank(message = "outlineItemId 不能为空") String outlineItemId,
        @NotBlank(message = "teacherId 不能为空") String teacherId,
        @NotBlank(message = "教室不能为空") @Size(max = 64) String classroom,
        @NotNull(message = "上课日期不能为空") LocalDate sessionDate,
        @NotNull(message = "开始时间不能为空") LocalTime startTime,
        @NotNull(message = "结束时间不能为空") LocalTime endTime) {
}
