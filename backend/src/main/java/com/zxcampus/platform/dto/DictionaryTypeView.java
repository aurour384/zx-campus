package com.zxcampus.platform.dto;

public record DictionaryTypeView(
        String typeId,
        String code,
        String name,
        String status,
        int sortOrder) {
}
