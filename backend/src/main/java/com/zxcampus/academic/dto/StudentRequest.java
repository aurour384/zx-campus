package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StudentRequest(
        @NotBlank @Size(max = 32) String studentNo,
        @NotBlank @Size(max = 64) String name,
        @Size(max = 128) String major,
        @Size(max = 32) String phone,
        @Size(max = 128) String email,
        @Size(max = 64) String accountId,
        @Size(max = 32) String classId) {
}
