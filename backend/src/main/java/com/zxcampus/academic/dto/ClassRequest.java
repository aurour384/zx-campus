package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ClassRequest(
        @NotBlank @Size(max = 64) String classCode,
        @NotBlank @Size(max = 128) String name,
        @Size(max = 32) String headTeacherId,
        @Size(max = 32) String courseVersionId) {
}
