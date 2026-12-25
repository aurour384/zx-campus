package com.zxcampus.academic.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 甲03 换版对比：把两个课程版本的四级目录按「名称路径」对齐后给出增删改与课时差异。
 *
 * <p>匹配口径说明：跨版本的目录项 id 会重新生成、parent_id 与 sort_order 都不可比，
 * 因此以「名称路径」（如 {@code Java 阶段/框架专题/Spring 章节/依赖注入}）作为唯一匹配键；
 * 路径不同的项先尝试按「层级 + 名称」唯一配对识别为移动，同名多处出现时不做猜测，
 * 按新增 + 删除如实呈现。
 */
public final class AcademicCourseCompareViews {

    private AcademicCourseCompareViews() {
    }

    /** 目录项的差异类型。 */
    public enum DiffType {
        /** 仅新版本存在。 */
        ADDED,
        /** 仅旧版本存在。 */
        REMOVED,
        /** 同名同层级但挂到了不同上级目录下。 */
        MOVED,
        /** 路径一致但课时、核心技术、启用状态或核对标记发生变化。 */
        MODIFIED,
        /** 完全一致（仅在计数中给出，不随明细返回）。 */
        UNCHANGED
    }

    /** 参与对比的版本标识。 */
    public record VersionRef(
            String courseVersionId, String versionCode, String name, String status,
            LocalDateTime publishedAt) {
    }

    /** 版本课时汇总：只统计参与发布的目录项，与整稿发布、分工、排课同一口径。 */
    public record VersionSummary(
            int stageCount, int topicCount, int chapterCount, int lessonCount, int totalHours) {
    }

    /** 各类差异的条数。 */
    public record DiffCounts(int added, int removed, int moved, int modified, int unchanged) {
    }

    /** 单个字段的变化。 */
    public record FieldChange(String field, String baseValue, String targetValue) {
    }

    /** 一条目录差异。path 为主路径（新增取新路径、删除取旧路径）；移动时 basePath 与 targetPath 分别给出。 */
    public record OutlineDiffEntry(
            String changeType, String level, String name, String path,
            String basePath, String targetPath, List<FieldChange> changedFields) {
    }

    public record CourseVersionCompareView(
            VersionRef base,
            VersionRef target,
            VersionSummary baseSummary,
            VersionSummary targetSummary,
            int hoursDelta,
            DiffCounts counts,
            List<OutlineDiffEntry> changes) {
    }
}
