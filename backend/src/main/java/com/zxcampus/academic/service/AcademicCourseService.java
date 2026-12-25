package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.CoursePublicationView;
import com.zxcampus.academic.dto.CourseVersionRequest;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.OutlineImportRequest;
import com.zxcampus.academic.dto.OutlineImportView;
import com.zxcampus.academic.dto.OutlineItemRequest;
import com.zxcampus.academic.dto.OutlineItemView;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.common.api.ApiException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 甲03（D2）：课程四级目录、标准课时汇总与整稿发布；发布后目录锁定，旧班仍按原版本查看。 */
@Service
public class AcademicCourseService {

    private static final List<String> LEVELS = List.of("STAGE", "TOPIC", "CHAPTER", "LESSON");

    private final CourseVersionMapper versionMapper;
    private final CourseOutlineItemMapper itemMapper;

    public AcademicCourseService(CourseVersionMapper versionMapper, CourseOutlineItemMapper itemMapper) {
        this.versionMapper = versionMapper;
        this.itemMapper = itemMapper;
    }

    public List<CourseVersionView> listCourseVersions() {
        return versionMapper.selectList(Wrappers.lambdaQuery(CourseVersionEntity.class)
                        .orderByAsc(CourseVersionEntity::getVersionCode))
                .stream()
                .map(AcademicCourseService::toVersionView)
                .toList();
    }

    @Transactional
    public CourseVersionView createCourseVersion(CourseVersionRequest request) {
        String versionCode = request.versionCode().trim();
        if (versionMapper.selectCount(Wrappers.lambdaQuery(CourseVersionEntity.class)
                .eq(CourseVersionEntity::getVersionCode, versionCode)) > 0) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CourseVersionEntity entity = new CourseVersionEntity();
        entity.setVersionCode(versionCode);
        entity.setName(request.name().trim());
        entity.setStatus("DRAFT");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            versionMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在");
        }
        return toVersionView(entity);
    }

    @Transactional
    public OutlineItemView addOutlineItem(OutlineItemRequest request) {
        CourseVersionEntity version = requireVersion(parseId(request.courseVersionId(), "courseVersionId"));
        if (!"DRAFT".equals(version.getStatus())) {
            throw conflict("COURSE_VERSION_LOCKED", "已发布的课程版本目录不可改写，请新建版本");
        }
        String level = request.level().trim().toUpperCase(java.util.Locale.ROOT);
        if (!LEVELS.contains(level)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "level 必须为 STAGE/TOPIC/CHAPTER/LESSON");
        }
        Long parentId = parseId(request.parentId(), "parentId");
        if (level.equals("STAGE")) {
            if (parentId != null) {
                throw ApiException.badRequest("VALIDATION_ERROR", "阶段不能指定上一级目录");
            }
        } else {
            if (parentId == null) {
                throw ApiException.badRequest("VALIDATION_ERROR", level + " 必须指定上一级目录");
            }
            CourseOutlineItemEntity parent = requireItem(parentId);
            if (!version.getId().equals(parent.getCourseVersionId())
                    || !LEVELS.get(LEVELS.indexOf(level) - 1).equals(parent.getLevel())) {
                throw ApiException.badRequest("VALIDATION_ERROR", "上一级目录层级或课程版本不匹配");
            }
        }
        int standardHours = request.standardHours();
        if (standardHours < 1) {
            throw ApiException.badRequest("VALIDATION_ERROR", "标准课时必须为正整数");
        }
        String name = request.name().trim();
        if (duplicateNameExists(version.getId(), parentId, name)) {
            throw conflict("DUPLICATE_OUTLINE_ITEM_NAME", "同一父级下已存在同名目录或课题");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CourseOutlineItemEntity entity = new CourseOutlineItemEntity();
        entity.setCourseVersionId(version.getId());
        entity.setParentId(parentId);
        entity.setLevel(level);
        entity.setName(name);
        entity.setCoreTechnology(blankToNull(request.coreTechnology()));
        entity.setStandardHours(standardHours);
        entity.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());
        entity.setStatus("ACTIVE");
        entity.setAiReviewed(!Boolean.FALSE.equals(request.aiReviewed()));
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            itemMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_OUTLINE_ITEM_NAME", "同一父级下已存在同名目录或课题");
        }
        return toItemView(entity);
    }

    public List<OutlineItemView> listOutlineItems(String courseVersionId) {
        Long versionId = parseId(courseVersionId, "courseVersionId");
        requireVersion(versionId);
        List<CourseOutlineItemEntity> all = itemMapper.selectList(Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                .eq(CourseOutlineItemEntity::getCourseVersionId, versionId)
                .orderByAsc(CourseOutlineItemEntity::getSortOrder)
                .orderByAsc(CourseOutlineItemEntity::getId));
        // 按四级目录树前序输出：父项一定先于子项，同级仍按 sort_order、id 排序
        Map<Long, List<CourseOutlineItemEntity>> childrenByParent = new java.util.LinkedHashMap<>();
        List<CourseOutlineItemEntity> roots = new java.util.ArrayList<>();
        for (CourseOutlineItemEntity item : all) {
            if (item.getParentId() == null) {
                roots.add(item);
            } else {
                childrenByParent.computeIfAbsent(item.getParentId(), key -> new java.util.ArrayList<>()).add(item);
            }
        }
        List<CourseOutlineItemEntity> ordered = new java.util.ArrayList<>();
        Set<Long> visited = new java.util.HashSet<>();
        appendPreOrder(roots, childrenByParent, ordered, visited);
        for (CourseOutlineItemEntity item : all) {
            if (visited.add(item.getId())) {
                ordered.add(item);
            }
        }
        return ordered.stream().map(AcademicCourseService::toItemView).toList();
    }

    private static void appendPreOrder(List<CourseOutlineItemEntity> nodes,
            Map<Long, List<CourseOutlineItemEntity>> childrenByParent,
            List<CourseOutlineItemEntity> ordered, Set<Long> visited) {
        for (CourseOutlineItemEntity node : nodes) {
            if (visited.add(node.getId())) {
                ordered.add(node);
                appendPreOrder(childrenByParent.getOrDefault(node.getId(), List.of()),
                        childrenByParent, ordered, visited);
            }
        }
    }

    /**
     * 批量导入课题：同一父级下同名课题跳过，不把原表的负责人、时间和执行进度带进课程。
     * 行内可通过 parentId 或 parentName 指定上一级，支持引用同批次先前行新建的目录。
     */
    @Transactional
    public OutlineImportView importOutlineItems(String courseVersionId, OutlineImportRequest request) {
        Long versionId = parseId(courseVersionId, "courseVersionId");
        CourseVersionEntity version = requireVersion(versionId);
        if (!"DRAFT".equals(version.getStatus())) {
            throw conflict("COURSE_VERSION_LOCKED", "已发布的课程版本目录不可改写，请新建版本");
        }
        List<CourseOutlineItemEntity> working = new ArrayList<>(itemMapper.selectList(
                Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                        .eq(CourseOutlineItemEntity::getCourseVersionId, versionId)));
        Set<String> keys = new HashSet<>();
        for (CourseOutlineItemEntity existing : working) {
            keys.add(itemKey(existing.getParentId(), existing.getName()));
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        List<OutlineItemView> created = new ArrayList<>();
        List<String> skippedNames = new ArrayList<>();
        for (OutlineImportRequest.OutlineImportRow row : request.rows()) {
            String level = row.level().trim().toUpperCase(Locale.ROOT);
            if (!LEVELS.contains(level)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "level 必须为 STAGE/TOPIC/CHAPTER/LESSON");
            }
            String name = row.name().trim();
            if (name.isEmpty()) {
                throw ApiException.badRequest("VALIDATION_ERROR", "目录名称不能为空");
            }
            if (row.standardHours() < 1) {
                throw ApiException.badRequest("VALIDATION_ERROR", "标准课时必须为正整数");
            }
            Long parentId = resolveImportParent(versionId, level, row.parentId(), row.parentName(), working);
            String key = itemKey(parentId, name);
            if (!keys.add(key)) {
                skippedNames.add(name);
                continue;
            }
            CourseOutlineItemEntity entity = new CourseOutlineItemEntity();
            entity.setCourseVersionId(versionId);
            entity.setParentId(parentId);
            entity.setLevel(level);
            entity.setName(name);
            entity.setCoreTechnology(blankToNull(row.coreTechnology()));
            entity.setStandardHours(row.standardHours());
            entity.setSortOrder(row.sortOrder() == null ? 0 : row.sortOrder());
            entity.setStatus("ACTIVE");
            entity.setAiReviewed(!Boolean.FALSE.equals(row.aiReviewed()));
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            try {
                itemMapper.insert(entity);
            } catch (DataIntegrityViolationException ex) {
                keys.remove(key);
                skippedNames.add(name);
                continue;
            }
            working.add(entity);
            created.add(toItemView(entity));
        }
        return new OutlineImportView(created.size(), skippedNames.size(), skippedNames, created);
    }

    /** 导出仅包含当前筛选范围，字段限于课程目录本身，不含原表负责人/时间/进度。 */
    public List<OutlineItemView> exportOutlineItems(String courseVersionId, String keyword, String level,
            String status, Boolean aiReviewed) {
        String kw = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        String lvl = level == null || level.isBlank() ? null : level.trim().toUpperCase(Locale.ROOT);
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        return listOutlineItems(courseVersionId).stream().filter(item -> {
            if (lvl != null && !lvl.equals(item.level())) {
                return false;
            }
            if (st != null && !st.equals(item.status())) {
                return false;
            }
            if (aiReviewed != null && aiReviewed != item.aiReviewed()) {
                return false;
            }
            if (kw.isEmpty()) {
                return true;
            }
            return (item.name() != null && item.name().toLowerCase(Locale.ROOT).contains(kw))
                    || (item.coreTechnology() != null && item.coreTechnology().toLowerCase(Locale.ROOT).contains(kw));
        }).toList();
    }

    private Long resolveImportParent(Long versionId, String level, String parentIdRaw, String parentNameRaw,
            List<CourseOutlineItemEntity> working) {
        boolean hasId = parentIdRaw != null && !parentIdRaw.isBlank();
        boolean hasName = parentNameRaw != null && !parentNameRaw.isBlank();
        if (level.equals("STAGE")) {
            if (hasId || hasName) {
                throw ApiException.badRequest("VALIDATION_ERROR", "阶段不能指定上一级目录");
            }
            return null;
        }
        String expectedParentLevel = LEVELS.get(LEVELS.indexOf(level) - 1);
        if (hasId) {
            Long parentId = parseId(parentIdRaw, "parentId");
            CourseOutlineItemEntity parent = requireItem(parentId);
            if (!versionId.equals(parent.getCourseVersionId())
                    || !expectedParentLevel.equals(parent.getLevel())) {
                throw ApiException.badRequest("VALIDATION_ERROR", "上一级目录层级或课程版本不匹配");
            }
            return parentId;
        }
        if (hasName) {
            String name = parentNameRaw.trim();
            List<CourseOutlineItemEntity> matches = working.stream()
                    .filter(item -> expectedParentLevel.equals(item.getLevel())
                            && "ACTIVE".equals(item.getStatus())
                            && name.equals(item.getName()))
                    .toList();
            if (matches.size() != 1) {
                throw ApiException.badRequest("VALIDATION_ERROR",
                        "上一级" + expectedParentLevel + "不存在或不唯一：" + name);
            }
            return matches.get(0).getId();
        }
        throw ApiException.badRequest("VALIDATION_ERROR", level + " 必须指定上一级目录");
    }

    private static String itemKey(Long parentId, String name) {
        return (parentId == null ? "ROOT" : parentId) + "::" + name;
    }

    /** 整稿发布：排除停用及未经人工核对的 AI 课题，发布后按版本汇总课时并锁定目录。 */
    @Transactional
    public CoursePublicationView publishCourseVersion(String courseVersionId) {
        CourseVersionEntity version = requireVersion(parseId(courseVersionId, "courseVersionId"));
        if (!"DRAFT".equals(version.getStatus())) {
            throw conflict("COURSE_VERSION_ALREADY_PUBLISHED", "该课程版本已发布，无需重复发布");
        }
        List<CourseOutlineItemEntity> all = itemMapper.selectList(Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                .eq(CourseOutlineItemEntity::getCourseVersionId, version.getId()));
        List<CourseOutlineItemEntity> eligible = all.stream().filter(AcademicCourseService::isEligible).toList();
        Set<Long> eligibleIds = eligible.stream().map(CourseOutlineItemEntity::getId)
                .collect(java.util.stream.Collectors.toSet());
        for (CourseOutlineItemEntity item : eligible) {
            if (item.getParentId() != null && !eligibleIds.contains(item.getParentId())) {
                throw ApiException.badRequest("VALIDATION_ERROR", "目录项 " + item.getName() + " 的上一级未核对或已停用");
            }
        }
        if (eligible.stream().noneMatch(item -> "LESSON".equals(item.getLevel()))) {
            throw ApiException.badRequest("VALIDATION_ERROR", "没有可发布的课题，整稿发布已取消");
        }
        int totalHours = eligible.stream()
                .filter(item -> "LESSON".equals(item.getLevel()))
                .mapToInt(CourseOutlineItemEntity::getStandardHours)
                .sum();
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        version.setStatus("PUBLISHED");
        version.setPublishedAt(now);
        version.setUpdatedAt(now);
        try {
            versionMapper.updateById(version);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("COURSE_VERSION_ALREADY_PUBLISHED", "该课程版本已发布");
        }
        return new CoursePublicationView(
                String.valueOf(version.getId()), version.getVersionCode(), version.getName(),
                countLevel(eligible, "STAGE"), countLevel(eligible, "TOPIC"),
                countLevel(eligible, "CHAPTER"), countLevel(eligible, "LESSON"),
                totalHours, now);
    }

    public CoursePublicationView getPublication(String courseVersionId) {
        CourseVersionEntity version = requireVersion(parseId(courseVersionId, "courseVersionId"));
        List<CourseOutlineItemEntity> eligible = itemMapper.selectList(Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                .eq(CourseOutlineItemEntity::getCourseVersionId, version.getId()))
                .stream().filter(AcademicCourseService::isEligible).toList();
        int totalHours = eligible.stream()
                .filter(item -> "LESSON".equals(item.getLevel()))
                .mapToInt(CourseOutlineItemEntity::getStandardHours)
                .sum();
        return new CoursePublicationView(
                String.valueOf(version.getId()), version.getVersionCode(), version.getName(),
                countLevel(eligible, "STAGE"), countLevel(eligible, "TOPIC"),
                countLevel(eligible, "CHAPTER"), countLevel(eligible, "LESSON"),
                totalHours, version.getPublishedAt());
    }

    private boolean duplicateNameExists(Long versionId, Long parentId, String name) {
        var query = Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                .eq(CourseOutlineItemEntity::getCourseVersionId, versionId)
                .eq(CourseOutlineItemEntity::getName, name);
        if (parentId == null) {
            query.isNull(CourseOutlineItemEntity::getParentId);
        } else {
            query.eq(CourseOutlineItemEntity::getParentId, parentId);
        }
        return itemMapper.selectCount(query) > 0;
    }

    /** 整稿发布、教师分工与排课共用的有效课题口径：启用且 AI 建议已人工核对。 */
    static boolean isEligible(CourseOutlineItemEntity item) {
        return "ACTIVE".equals(item.getStatus()) && !Boolean.FALSE.equals(item.getAiReviewed());
    }

    private static int countLevel(List<CourseOutlineItemEntity> items, String level) {
        return (int) items.stream().filter(item -> level.equals(item.getLevel())).count();
    }

    private CourseVersionEntity requireVersion(Long versionId) {
        if (versionId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "courseVersionId 不能为空");
        }
        CourseVersionEntity entity = versionMapper.selectById(versionId);
        if (entity == null) {
            throw ApiException.notFound("COURSE_VERSION_NOT_FOUND", "未找到该课程版本");
        }
        return entity;
    }

    private CourseOutlineItemEntity requireItem(Long itemId) {
        CourseOutlineItemEntity entity = itemMapper.selectById(itemId);
        if (entity == null) {
            throw ApiException.notFound("OUTLINE_ITEM_NOT_FOUND", "未找到该目录项");
        }
        return entity;
    }

    private static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private static CourseVersionView toVersionView(CourseVersionEntity entity) {
        return new CourseVersionView(
                String.valueOf(entity.getId()), entity.getVersionCode(), entity.getName(),
                entity.getStatus(), entity.getPublishedAt());
    }

    private static OutlineItemView toItemView(CourseOutlineItemEntity entity) {
        return new OutlineItemView(
                String.valueOf(entity.getId()), String.valueOf(entity.getCourseVersionId()),
                entity.getParentId() == null ? null : String.valueOf(entity.getParentId()),
                entity.getLevel(), entity.getName(), entity.getCoreTechnology(),
                entity.getStandardHours(), entity.getSortOrder() == null ? 0 : entity.getSortOrder(),
                entity.getStatus(), !Boolean.FALSE.equals(entity.getAiReviewed()));
    }
}
