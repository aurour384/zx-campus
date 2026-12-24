package com.zxcampus.insight.dto;

import java.util.List;

public record StudentPageView(
        int total,
        int page,
        int pageSize,
        List<StudentRowView> items
) {
}
