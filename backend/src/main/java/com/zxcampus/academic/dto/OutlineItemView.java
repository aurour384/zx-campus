package com.zxcampus.academic.dto;

public record OutlineItemView(
        String itemId,
        String courseVersionId,
        String parentId,
        String level,
        String name,
        String coreTechnology,
        int standardHours,
        int sortOrder,
        String status,
        boolean aiReviewed) {
}
