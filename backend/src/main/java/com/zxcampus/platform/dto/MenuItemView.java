package com.zxcampus.platform.dto;

public record MenuItemView(
        String id,
        String parentId,
        String code,
        String name,
        String path,
        String icon,
        int sortOrder) {
}
