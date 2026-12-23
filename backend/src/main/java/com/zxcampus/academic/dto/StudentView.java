package com.zxcampus.academic.dto;

public record StudentView(
        String studentId,
        String studentNo,
        String name,
        String major,
        String phone,
        String email,
        String accountId,
        String classId,
        String status,
        boolean unassigned) {
}
