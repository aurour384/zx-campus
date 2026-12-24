package com.zxcampus.academic.dto;

public record TeacherAssignmentView(
        String assignmentId,
        String trainingPlanId,
        String outlineItemId,
        String teacherId,
        String status) {
}
