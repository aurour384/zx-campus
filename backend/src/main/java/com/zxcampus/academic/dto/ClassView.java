package com.zxcampus.academic.dto;

public record ClassView(
        String classId,
        String classCode,
        String name,
        String headTeacherId,
        String courseVersionId,
        String status) {
}
