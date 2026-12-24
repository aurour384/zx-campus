package com.zxcampus.academic.dto;

import java.time.LocalDate;
import java.time.LocalTime;

public record SessionView(
        String sessionId,
        String trainingPlanId,
        String classId,
        String teacherId,
        String outlineItemId,
        String classroom,
        LocalDate sessionDate,
        LocalTime startTime,
        LocalTime endTime,
        String status) {
}
