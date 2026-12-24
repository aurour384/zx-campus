package com.zxcampus.academic.dto;

public record TrainingPlanView(
        String trainingPlanId,
        String classId,
        String courseVersionId,
        String name,
        String status) {
}
