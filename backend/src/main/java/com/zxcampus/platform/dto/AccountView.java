package com.zxcampus.platform.dto;

import java.util.List;

public record AccountView(
        String accountId,
        String username,
        String displayName,
        String status,
        List<String> roles) {
}
