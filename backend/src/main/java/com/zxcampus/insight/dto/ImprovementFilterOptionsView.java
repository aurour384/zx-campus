package com.zxcampus.insight.dto;

import java.util.List;

/** A16「改进」筛选可选项：班级、课程（课程版本）、批次。 */
public record ImprovementFilterOptionsView(
        List<ImprovementOptionView> classes,
        List<ImprovementOptionView> courses,
        List<ImprovementOptionView> batches
) {
}
