package com.zxcampus.insight.dto;

/** A16「改进」筛选下拉的一项：id 为班级/课程版本/批次标识，label 为展示名。 */
public record ImprovementOptionView(
        String id,
        String label
) {
}
