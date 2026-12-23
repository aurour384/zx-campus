package com.zxcampus.academic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AccountBindingRequest(@NotBlank @Size(max = 64) String accountId) {
}
