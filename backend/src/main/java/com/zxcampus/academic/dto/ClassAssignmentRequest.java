package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClassAssignmentRequest(@NotBlank @Size(max = 32) String classId) {
}
