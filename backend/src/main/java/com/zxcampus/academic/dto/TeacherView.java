package com.zxcampus.academic.dto;

public record TeacherView(
        String teacherId,
        String employeeNo,
        String name,
        String accountId,
        String teachingDirection,
        String qualification,
        String phone,
        String email,
        String status) {
}
