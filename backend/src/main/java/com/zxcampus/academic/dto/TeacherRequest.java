package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TeacherRequest(
        @NotBlank @Size(max = 32) String employeeNo,
        @NotBlank @Size(max = 64) String name,
        @Size(max = 64) String accountId,
        @Size(max = 255) String teachingDirection,
        @Size(max = 255) String qualification,
        @Size(max = 32) String phone,
        @Size(max = 128) String email) {
}
