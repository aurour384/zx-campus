package com.zxcampus.platform.dto;

public record DictionaryItemView(
        String itemId,
        String typeId,
        String code,
        String label,
        String storageValue,
        String status,
        int sortOrder) {
}
