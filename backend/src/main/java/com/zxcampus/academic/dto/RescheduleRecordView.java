package com.zxcampus.academic.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** 甲04：排课改期留痕视图（旧时间与原因可追）。 */
public record RescheduleRecordView(
        String rescheduleId,
        String sessionId,
        LocalDate oldSessionDate,
        LocalTime oldStartTime,
        LocalTime oldEndTime,
        String oldClassroom,
        LocalDate newSessionDate,
        LocalTime newStartTime,
        LocalTime newEndTime,
        String newClassroom,
        String reason,
        String operator,
        LocalDateTime createdAt) {
}
