package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.CourseVersionCompareView;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.DiffCounts;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.DiffType;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.FieldChange;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.OutlineDiffEntry;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.VersionRef;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.VersionSummary;
import com.zxcampus.academic.dto.CoursePublicationView;
import com.zxcampus.academic.dto.CourseVersionRevisionView;
import com.zxcampus.academic.dto.CourseVersionRequest;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.OutlineImportRequest;
import com.zxcampus.academic.dto.OutlineImportView;
import com.zxcampus.academic.dto.OutlineItemRequest;
import com.zxcampus.academic.dto.OutlineItemView;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.entity.TrainingPlanEntity;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.academic.mapper.TrainingPlanMapper;
import com.zxcampus.common.api.ApiException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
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
    private final TrainingPlanMapper trainingPlanMapper;
    private final TeachingAssignmentMapper assignmentMapper;

    public AcademicCourseService(CourseVersionMapper versionMapper, CourseOutlineItemMapper itemMapper,
            TrainingPlanMapper trainingPlanMapper, TeachingAssignmentMapper assignmentMapper) {
        this.versionMapper = versionMapper;
        this.itemMapper = itemMapper;
        this.trainingPlanMapper = trainingPlanMapper;
        this.assignmentMapper = assignmentMapper;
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
        // 防御性拦截（正常流程不可达）：培养计划只能绑定 PUBLISHED 版本，而这里第一步就要求 DRAFT，
        // 所以 DRAFT 版本不应存在 ACTIVE 培养计划；仅当库里有脏数据时才可能命中。
        // 真正防止「改写已发布版本」的是导入/改目录的 COURSE_VERSION_LOCKED，以及换版走修订稿流程。
        var staffedPlans = trainingPlanMapper.selectList(Wrappers.lambdaQuery(TrainingPlanEntity.class)
                .eq(TrainingPlanEntity::getCourseVersionId, version.getId())
                .eq(TrainingPlanEntity::getStatus, "ACTIVE"));
        if (!staffedPlans.isEmpty()) {
            Set<Long> planIds = staffedPlans.stream().map(TrainingPlanEntity::getId)
                    .collect(java.util.stream.Collectors.toSet());
            long assigned = assignmentMapper.selectCount(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                    .in(TeachingAssignmentEntity::getTrainingPlanId, planIds));
            if (assigned > 0) {
                throw conflict("COURSE_VERSION_ASSIGNMENT_EXISTS",
                        "该课程版本已有班级完成教师分工，不可整版改写；请为需要换版的班级新建版本后重新分配");
            }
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

    /**
     * 甲03 换版：从已发布版本复制四级目录生成一份修订稿（DRAFT），编码为「父版本编码-vN」。
     * 复制保留层级、课题名、核心技术、标准课时、排序、停用与核对标记——发布时仍会排除停用与未核对项，
     * 修订稿可以放心从整本目录开始改。旧版本与绑定旧版本的班级不受影响。
     */
    @Transactional
    public CourseVersionRevisionView reviseCourseVersion(String courseVersionId) {
        CourseVersionEntity source = requireVersion(parseId(courseVersionId, "courseVersionId"));
        if (!"PUBLISHED".equals(source.getStatus())) {
            throw conflict("COURSE_VERSION_NOT_PUBLISHED", "只有已发布的课程版本才能生成修订稿");
        }
        String versionCode = nextRevisionCode(source.getVersionCode());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CourseVersionEntity revision = new CourseVersionEntity();
        revision.setVersionCode(versionCode);
        revision.setName(source.getName() + "（修订）");
        revision.setStatus("DRAFT");
        revision.setCreatedAt(now);
        revision.setUpdatedAt(now);
        try {
            versionMapper.insert(revision);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在：" + versionCode);
        }

        // 按前序复制并建立新旧 id 映射，复制过程中子项的 parent_id 换成新版本里的父项
        List<CourseOutlineItemEntity> sourceItems = new ArrayList<>(itemMapper.selectList(
                Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                        .eq(CourseOutlineItemEntity::getCourseVersionId, source.getId())
                        .orderByAsc(CourseOutlineItemEntity::getSortOrder)
                        .orderByAsc(CourseOutlineItemEntity::getId)));
        Map<Long, List<CourseOutlineItemEntity>> childrenByParent = new java.util.LinkedHashMap<>();
        List<CourseOutlineItemEntity> roots = new ArrayList<>();
        for (CourseOutlineItemEntity item : sourceItems) {
            if (item.getParentId() == null) {
                roots.add(item);
            } else {
                childrenByParent.computeIfAbsent(item.getParentId(), key -> new ArrayList<>()).add(item);
            }
        }
        List<CourseOutlineItemEntity> ordered = new ArrayList<>();
        appendPreOrder(roots, childrenByParent, ordered, new java.util.HashSet<>());
        if (ordered.size() < sourceItems.size()) {
            throw conflict("COURSE_VERSION_OUTLINE_INVALID",
                    "目录层级异常：有 " + (sourceItems.size() - ordered.size())
                            + " 项未挂到根下（孤儿或循环），无法生成修订稿");
        }
        Map<Long, Long> idMapping = new java.util.HashMap<>();
        for (CourseOutlineItemEntity item : ordered) {
            CourseOutlineItemEntity copy = new CourseOutlineItemEntity();
            copy.setCourseVersionId(revision.getId());
            Long newParentId = null;
            if (item.getParentId() != null) {
                newParentId = idMapping.get(item.getParentId());
                if (newParentId == null) {
                    throw conflict("COURSE_VERSION_OUTLINE_INVALID",
                            "目录层级异常：项「" + item.getName() + "」的上级不属于该版本，无法生成修订稿");
                }
            }
            copy.setParentId(newParentId);
            copy.setLevel(item.getLevel());
            copy.setName(item.getName());
            copy.setCoreTechnology(item.getCoreTechnology());
            copy.setStandardHours(item.getStandardHours());
            copy.setSortOrder(item.getSortOrder() == null ? 0 : item.getSortOrder());
            copy.setStatus(item.getStatus());
            copy.setAiReviewed(!Boolean.FALSE.equals(item.getAiReviewed()));
            copy.setCreatedAt(now);
            copy.setUpdatedAt(now);
            itemMapper.insert(copy);
            idMapping.put(item.getId(), copy.getId());
        }
        List<OutlineItemView> items = listOutlineItems(String.valueOf(revision.getId()));
        return new CourseVersionRevisionView(
                String.valueOf(revision.getId()), revision.getVersionCode(), revision.getName(),
                revision.getStatus(), String.valueOf(source.getId()), source.getVersionCode(),
                items.size(), items, now);
    }

    /**
     * 修订稿编码：在父版本编码后追加 -vN，N 取「同一演进线已存在的最大序号 + 1」。
     * 父版本本身是修订稿（如 4001-v2）时先剥离 -vN 后缀归一化到根编码，避免 4001-v2-v2 越叠越长：
     * 4001 → 4001-v2 → 4001-v3；从 4001-v2 再修订同样得到 4001-v3，保持同一条演进线。
     */
    String nextRevisionCode(String baseVersionCode) {
        String base = baseVersionCode.trim();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("^(\\d+)(?:-v\\d+)?$").matcher(base);
        String prefix = matcher.matches() ? matcher.group(1) + "-v" : base + "-v";
        int max = 1;
        List<CourseVersionEntity> existing = versionMapper.selectList(Wrappers.lambdaQuery(CourseVersionEntity.class)
                .likeRight(CourseVersionEntity::getVersionCode, prefix));
        for (CourseVersionEntity entity : existing) {
            try {
                int seq = Integer.parseInt(entity.getVersionCode().substring(prefix.length()));
                max = Math.max(max, seq);
            } catch (RuntimeException ignored) {
                // 编码形如 4001-v2 之外的同前缀版本（如 4001-vOld）不参与序号计算
            }
        }
        return prefix + (max + 1);
    }

    /**
     * 甲03 换版对比：按「名称路径」对齐两个版本的四级目录，给出增删改、移动与课时差异。
     * 课时汇总只统计参与发布的 LESSON，与整稿发布、教师分工、排课同一口径。
     */
    public CourseVersionCompareView compareCourseVersions(String courseVersionId, String withVersionId) {
        CourseVersionEntity base = requireVersion(parseId(courseVersionId, "courseVersionId"));
        // controller 的 @RequestParam("with") 已保证必填，这里的空值校验仅防御直接调用 service 的场景。
        Long withId = parseId(withVersionId, "with");
        if (withId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "with 不能为空");
        }
        CourseVersionEntity target = requireVersion(withId);
        if (base.getId().equals(target.getId())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "同一课程版本无需对比");
        }
        List<CourseOutlineItemEntity> baseItems = loadOutline(base.getId());
        List<CourseOutlineItemEntity> targetItems = loadOutline(target.getId());
        Map<Long, String> basePaths = buildPaths(baseItems);
        Map<Long, String> targetPaths = buildPaths(targetItems);

        Map<String, CourseOutlineItemEntity> baseByPath = new LinkedHashMap<>();
        for (CourseOutlineItemEntity item : baseItems) {
            baseByPath.putIfAbsent(basePaths.get(item.getId()), item);
        }
        Map<String, CourseOutlineItemEntity> targetByPath = new LinkedHashMap<>();
        for (CourseOutlineItemEntity item : targetItems) {
            targetByPath.putIfAbsent(targetPaths.get(item.getId()), item);
        }

        List<OutlineDiffEntry> changes = new ArrayList<>();
        int modified = 0;
        int unchanged = 0;
        List<CourseOutlineItemEntity> baseOnly = new ArrayList<>();
        List<CourseOutlineItemEntity> targetOnly = new ArrayList<>();

        for (Map.Entry<String, CourseOutlineItemEntity> entry : baseByPath.entrySet()) {
            CourseOutlineItemEntity counterpart = targetByPath.get(entry.getKey());
            if (counterpart == null) {
                baseOnly.add(entry.getValue());
                continue;
            }
            List<FieldChange> fieldChanges = diffFields(entry.getValue(), counterpart);
            if (fieldChanges.isEmpty()) {
                unchanged++;
            } else {
                modified++;
                changes.add(new OutlineDiffEntry(DiffType.MODIFIED.name(), entry.getValue().getLevel(),
                        entry.getValue().getName(), entry.getKey(), entry.getKey(), entry.getKey(), fieldChanges));
            }
        }
        for (Map.Entry<String, CourseOutlineItemEntity> entry : targetByPath.entrySet()) {
            if (!baseByPath.containsKey(entry.getKey())) {
                targetOnly.add(entry.getValue());
            }
        }

        // 同名同层级且两版各只有一项时判为移动；同名多处出现时不做猜测，如实拆成删除 + 新增
        Map<String, List<CourseOutlineItemEntity>> baseOnlyByName = groupByLevelAndName(baseOnly);
        Map<String, List<CourseOutlineItemEntity>> targetOnlyByName = groupByLevelAndName(targetOnly);
        int moved = 0;
        for (Map.Entry<String, List<CourseOutlineItemEntity>> entry : baseOnlyByName.entrySet()) {
            List<CourseOutlineItemEntity> candidates = targetOnlyByName.get(entry.getKey());
            if (entry.getValue().size() != 1 || candidates == null || candidates.size() != 1) {
                continue;
            }
            CourseOutlineItemEntity from = entry.getValue().get(0);
            CourseOutlineItemEntity to = candidates.get(0);
            moved++;
            changes.add(new OutlineDiffEntry(DiffType.MOVED.name(), from.getLevel(), from.getName(),
                    targetPaths.get(to.getId()), basePaths.get(from.getId()), targetPaths.get(to.getId()),
                    diffFields(from, to)));
            baseOnly.remove(from);
            targetOnly.remove(to);
        }

        for (CourseOutlineItemEntity item : baseOnly) {
            changes.add(new OutlineDiffEntry(DiffType.REMOVED.name(), item.getLevel(), item.getName(),
                    basePaths.get(item.getId()), basePaths.get(item.getId()), null, List.of()));
        }
        for (CourseOutlineItemEntity item : targetOnly) {
            changes.add(new OutlineDiffEntry(DiffType.ADDED.name(), item.getLevel(), item.getName(),
                    targetPaths.get(item.getId()), null, targetPaths.get(item.getId()), List.of()));
        }
        changes.sort(java.util.Comparator
                .comparingInt((OutlineDiffEntry entry) -> LEVELS.indexOf(entry.level()))
                .thenComparing(OutlineDiffEntry::path));

        VersionSummary baseSummary = summarize(baseItems);
        VersionSummary targetSummary = summarize(targetItems);
        // 此时 baseOnly / targetOnly 中已剔除被判为移动的项，剩余数量即真正的新增与删除
        return new CourseVersionCompareView(
                toVersionRef(base), toVersionRef(target), baseSummary, targetSummary,
                targetSummary.totalHours() - baseSummary.totalHours(),
                new DiffCounts(targetOnly.size(), baseOnly.size(), moved, modified, unchanged),
                changes);
    }

    private List<CourseOutlineItemEntity> loadOutline(Long versionId) {
        return itemMapper.selectList(Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                .eq(CourseOutlineItemEntity::getCourseVersionId, versionId)
                .orderByAsc(CourseOutlineItemEntity::getSortOrder)
                .orderByAsc(CourseOutlineItemEntity::getId));
    }

    /** 为每个目录项算出一条名称路径，作为跨版本的匹配键（id 与 parent_id 跨版本不可比）。 */
    private static Map<Long, String> buildPaths(List<CourseOutlineItemEntity> items) {
        Map<Long, CourseOutlineItemEntity> byId = new java.util.HashMap<>();
        for (CourseOutlineItemEntity item : items) {
            byId.put(item.getId(), item);
        }
        Map<Long, String> paths = new java.util.HashMap<>();
        for (CourseOutlineItemEntity item : items) {
            resolvePath(item, byId, paths, new HashSet<>());
        }
        return paths;
    }

    private static String resolvePath(CourseOutlineItemEntity item, Map<Long, CourseOutlineItemEntity> byId,
            Map<Long, String> cache, Set<Long> visiting) {
        String cached = cache.get(item.getId());
        if (cached != null) {
            return cached;
        }
        // 防御脏数据里的父子环：成环时以自身名称收尾，避免无限递归
        if (!visiting.add(item.getId())) {
            return item.getName();
        }
        CourseOutlineItemEntity parent = item.getParentId() == null ? null : byId.get(item.getParentId());
        String path = parent == null ? item.getName() : resolvePath(parent, byId, cache, visiting) + "/" + item.getName();
        visiting.remove(item.getId());
        cache.put(item.getId(), path);
        return path;
    }

    private static Map<String, List<CourseOutlineItemEntity>> groupByLevelAndName(
            List<CourseOutlineItemEntity> items) {
        Map<String, List<CourseOutlineItemEntity>> grouped = new java.util.LinkedHashMap<>();
        for (CourseOutlineItemEntity item : items) {
            grouped.computeIfAbsent(item.getLevel() + "\u0000" + item.getName(), key -> new ArrayList<>()).add(item);
        }
        return grouped;
    }

    /** 只比对影响教学内容与课时的字段；sort_order 属于展示顺序，单独变动不算改版。 */
    private static List<FieldChange> diffFields(CourseOutlineItemEntity base, CourseOutlineItemEntity target) {
        List<FieldChange> diffs = new ArrayList<>();
        if (!java.util.Objects.equals(base.getStandardHours(), target.getStandardHours())) {
            diffs.add(new FieldChange("standardHours", String.valueOf(base.getStandardHours()),
                    String.valueOf(target.getStandardHours())));
        }
        if (!java.util.Objects.equals(blankToNull(base.getCoreTechnology()), blankToNull(target.getCoreTechnology()))) {
            diffs.add(new FieldChange("coreTechnology", base.getCoreTechnology(), target.getCoreTechnology()));
        }
        if (!java.util.Objects.equals(base.getStatus(), target.getStatus())) {
            diffs.add(new FieldChange("status", base.getStatus(), target.getStatus()));
        }
        boolean baseReviewed = !Boolean.FALSE.equals(base.getAiReviewed());
        boolean targetReviewed = !Boolean.FALSE.equals(target.getAiReviewed());
        if (baseReviewed != targetReviewed) {
            diffs.add(new FieldChange("aiReviewed", String.valueOf(baseReviewed), String.valueOf(targetReviewed)));
        }
        return diffs;
    }

    private static VersionSummary summarize(List<CourseOutlineItemEntity> items) {
        List<CourseOutlineItemEntity> eligible = items.stream().filter(AcademicCourseService::isEligible).toList();
        int totalHours = eligible.stream()
                .filter(item -> "LESSON".equals(item.getLevel()))
                .mapToInt(CourseOutlineItemEntity::getStandardHours)
                .sum();
        return new VersionSummary(
                countLevel(eligible, "STAGE"), countLevel(eligible, "TOPIC"),
                countLevel(eligible, "CHAPTER"), countLevel(eligible, "LESSON"), totalHours);
    }

    private static VersionRef toVersionRef(CourseVersionEntity entity) {
        return new VersionRef(String.valueOf(entity.getId()), entity.getVersionCode(), entity.getName(),
                entity.getStatus(), entity.getPublishedAt());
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
