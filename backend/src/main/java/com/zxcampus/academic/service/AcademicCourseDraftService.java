package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.CourseDraftRequest;
import com.zxcampus.academic.dto.CourseDraftView;
import com.zxcampus.academic.dto.DraftReviewRequest;
import com.zxcampus.academic.dto.DraftReviewView;
import com.zxcampus.academic.dto.OutlineItemView;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiInvocationDetailView;
import com.zxcampus.insight.dto.AiWorkflowRunView;
import com.zxcampus.insight.dto.CreateAiInvocationRequest;
import com.zxcampus.insight.dto.InvokeAiWorkflowRequest;
import com.zxcampus.insight.port.AiWorkflow;
import com.zxcampus.insight.port.AiWorkflowRepository;
import com.zxcampus.insight.port.AiWorkflowStatus;
import com.zxcampus.insight.service.AiInvocationService;
import com.zxcampus.insight.service.AiWorkflowService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * 甲07：课程草案生成与人工核对入稿。
 *
 * <p>草案优先调用丙侧已发布的 {@code COURSE_DRAFT} 编排（同步 invoke，结果在
 * {@code steps[0].output} 的 JSON 字符串里，可能带 ```json 代码块），按
 * {@code {"items":[{"level","name","parentIndex","sortOrder"}]}} 结构落目录；
 * 编排未发布、调用失败、返回模拟结果或解析失败时，回退本地模板草案。
 * 所有草案课题先标记 ai_reviewed=0；整稿发布按既有规则排除未核对课题，
 * 只有经过人工核对（ai_reviewed=1）的 LESSON 才能进入正式稿。
 */
@Service
public class AcademicCourseDraftService {

    private static final String COURSE_DRAFT_BIZ_TYPE = "COURSE_DRAFT";
    private static final String CAPABILITY_CODE = "COURSE_OUTLINE_DRAFT";
    private static final String CAPABILITY_VERSION = "v1";
    private static final String WORKFLOW_CODE = "COURSE_DRAFT";
    private static final Set<String> LEVELS = Set.of("STAGE", "TOPIC", "CHAPTER", "LESSON");

    private final CourseVersionMapper versionMapper;
    private final CourseOutlineItemMapper itemMapper;
    private final AiInvocationService aiInvocationService;
    private final AiWorkflowService workflowService;
    private final AiWorkflowRepository workflowRepository;
    private final ObjectMapper objectMapper;

    public AcademicCourseDraftService(CourseVersionMapper versionMapper, CourseOutlineItemMapper itemMapper,
            AiInvocationService aiInvocationService, AiWorkflowService workflowService,
            AiWorkflowRepository workflowRepository, ObjectMapper objectMapper) {
        this.versionMapper = versionMapper;
        this.itemMapper = itemMapper;
        this.aiInvocationService = aiInvocationService;
        this.workflowService = workflowService;
        this.workflowRepository = workflowRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CourseDraftView generateCourseDraft(CourseDraftRequest request) {
        String versionCode = request.versionCode().trim();
        if (versionMapper.selectCount(Wrappers.lambdaQuery(CourseVersionEntity.class)
                .eq(CourseVersionEntity::getVersionCode, versionCode)) > 0) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在");
        }
        String name = request.name().trim();
        List<String> topicHints = normalizeTopicHints(request.topicHints());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CourseVersionEntity version = new CourseVersionEntity();
        version.setVersionCode(versionCode);
        version.setName(name);
        version.setStatus("DRAFT");
        version.setCreatedAt(now);
        version.setUpdatedAt(now);
        try {
            versionMapper.insert(version);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在");
        }

        String payload = buildPayload(versionCode, name, topicHints, request.inputVersion());
        List<OutlineItemView> created = new ArrayList<>();
        try {
            created.addAll(generateWithWorkflow(version.getId(), versionCode, payload, now));
        } catch (RuntimeException ex) {
            created.clear();
        }
        if (created.isEmpty()) {
            created = generateLocalTemplate(version.getId(), name, topicHints, now);
        }
        AiInvocationDetailView invocation = aiInvocationService.create(new CreateAiInvocationRequest(
                COURSE_DRAFT_BIZ_TYPE, versionCode, CAPABILITY_CODE, CAPABILITY_VERSION,
                request.inputVersion(), request.initiatorId(),
                "academic_course_version/" + version.getId(), payload));
        return new CourseDraftView(
                String.valueOf(version.getId()), versionCode,
                invocation.invocation().id(), invocation.taskId(),
                invocation.invocation().simulated(), created.size(), created);
    }

    /**
     * 调丙侧 COURSE_DRAFT 编排（同步），把 steps[0].output 里的 items 落成目录。
     * 编排未发布、失败、模拟结果或解析不出条目时返回空列表，由调用方回退本地模板。
     */
    private List<OutlineItemView> generateWithWorkflow(Long versionId, String versionCode, String payload,
            LocalDateTime now) {
        Optional<AiWorkflow> workflow = workflowRepository.findWorkflowByCode(WORKFLOW_CODE);
        if (workflow.isEmpty() || workflow.get().status() != AiWorkflowStatus.PUBLISHED) {
            return List.of();
        }
        AiWorkflowRunView run = workflowService.invoke(workflow.get().id(),
                new InvokeAiWorkflowRequest(versionCode, payload));
        if (!run.success() || run.steps().isEmpty()) {
            return List.of();
        }
        AiWorkflowRunView.StepRun step = run.steps().get(0);
        if (step.simulated() || step.output() == null || step.output().isBlank()) {
            return List.of();
        }
        List<DraftItem> items = parseDraftItems(step.output());
        if (items.isEmpty()) {
            return List.of();
        }
        return insertDraftItems(versionId, items, now);
    }

    private List<OutlineItemView> generateLocalTemplate(Long versionId, String name, List<String> topicHints,
            LocalDateTime now) {
        List<OutlineItemView> created = new ArrayList<>();
        CourseOutlineItemEntity stage = insertItem(versionId, null, "STAGE", "草案-" + name, 2, 0, now);
        created.add(toItemView(stage));
        int sortOrder = 1;
        for (String topic : topicHints) {
            CourseOutlineItemEntity topicItem = insertItem(versionId, stage.getId(), "TOPIC",
                    topic, 2, sortOrder++, now);
            CourseOutlineItemEntity chapter = insertItem(versionId, topicItem.getId(), "CHAPTER",
                    topic + "·基础章节", 2, sortOrder++, now);
            CourseOutlineItemEntity lesson = insertItem(versionId, chapter.getId(), "LESSON",
                    topic + "·课题草案", 2, sortOrder++, now);
            created.add(toItemView(topicItem));
            created.add(toItemView(chapter));
            created.add(toItemView(lesson));
        }
        return created;
    }

    /** 解析编排输出：剥掉 ```json 代码块后读 {"items":[...]}，非法条目丢弃。 */
    private List<DraftItem> parseDraftItems(String raw) {
        String json = stripCodeFence(raw);
        try {
            JsonNode array = objectMapper.readTree(json).path("items");
            if (!array.isArray()) {
                return List.of();
            }
            List<DraftItem> items = new ArrayList<>();
            for (JsonNode node : array) {
                String level = node.path("level").asText("").trim().toUpperCase();
                String name = node.path("name").asText("").trim();
                if (name.isEmpty() || !LEVELS.contains(level)) {
                    continue;
                }
                int parentIndex = node.hasNonNull("parentIndex") ? node.path("parentIndex").asInt(-1) : -1;
                int sortOrder = node.hasNonNull("sortOrder")
                        ? node.path("sortOrder").asInt(items.size() + 1) : items.size() + 1;
                items.add(new DraftItem(level, name, parentIndex, sortOrder));
            }
            return items;
        } catch (RuntimeException ex) {
            return List.of();
        }
    }

    /**
     * parentIndex 指向 items 数组下标（-1/缺省为根）。父级尚未插入的条目先挂起，
     * 下一轮再试；始终无法挂到合法父级的孤儿条目丢弃。
     */
    private List<OutlineItemView> insertDraftItems(Long versionId, List<DraftItem> items, LocalDateTime now) {
        List<IndexedItem> pending = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            pending.add(new IndexedItem(i, items.get(i)));
        }
        Map<Integer, CourseOutlineItemEntity> inserted = new HashMap<>();
        List<OutlineItemView> views = new ArrayList<>();
        boolean progress = true;
        while (progress && !pending.isEmpty()) {
            progress = false;
            Iterator<IndexedItem> iterator = pending.iterator();
            while (iterator.hasNext()) {
                IndexedItem mine = iterator.next();
                int parentIndex = mine.item().parentIndex();
                CourseOutlineItemEntity parent = parentIndex < 0 ? null : inserted.get(parentIndex);
                if (parentIndex >= 0 && parent == null) {
                    continue;
                }
                CourseOutlineItemEntity entity = insertItem(versionId,
                        parent == null ? null : parent.getId(), mine.item().level(),
                        mine.item().name(), 2, mine.item().sortOrder(), now);
                inserted.put(mine.index(), entity);
                views.add(toItemView(entity));
                iterator.remove();
                progress = true;
            }
        }
        return views;
    }

    @Transactional
    public DraftReviewView reviewDraft(String courseVersionId, DraftReviewRequest request) {
        Long versionId = parseId(courseVersionId, "courseVersionId");
        CourseVersionEntity version = versionMapper.selectById(versionId);
        if (version == null) {
            throw ApiException.notFound("COURSE_VERSION_NOT_FOUND", "未找到该课程版本");
        }
        if (!"DRAFT".equals(version.getStatus())) {
            throw conflict("COURSE_VERSION_LOCKED", "已发布的课程版本目录不可改写，请新建修订稿后核对");
        }
        Set<Long> requestedIds = new HashSet<>();
        for (String raw : request.itemIds()) {
            requestedIds.add(parseId(raw, "itemIds"));
        }
        List<CourseOutlineItemEntity> items = itemMapper.selectList(
                Wrappers.lambdaQuery(CourseOutlineItemEntity.class)
                        .eq(CourseOutlineItemEntity::getCourseVersionId, versionId));
        Set<Long> knownIds = new HashSet<>();
        for (CourseOutlineItemEntity item : items) {
            knownIds.add(item.getId());
        }
        for (Long id : requestedIds) {
            if (!knownIds.contains(id)) {
                throw ApiException.badRequest("VALIDATION_ERROR", "课题 " + id + " 不属于该课程版本");
            }
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        for (CourseOutlineItemEntity item : items) {
            if (requestedIds.contains(item.getId()) && !Boolean.TRUE.equals(item.getAiReviewed())) {
                item.setAiReviewed(true);
                item.setUpdatedAt(now);
                itemMapper.updateById(item);
            }
        }
        java.util.Map<Long, CourseOutlineItemEntity> byId = new java.util.HashMap<>();
        for (CourseOutlineItemEntity item : items) {
            byId.put(item.getId(), item);
        }
        int unreviewedCount = 0;
        boolean canPublish = false;
        for (CourseOutlineItemEntity item : items) {
            if (!Boolean.TRUE.equals(item.getAiReviewed())) {
                unreviewedCount++;
                continue;
            }
            if ("ACTIVE".equals(item.getStatus()) && "LESSON".equals(item.getLevel())
                    && parentChainReviewed(item, byId)) {
                canPublish = true;
            }
        }
        return new DraftReviewView(String.valueOf(versionId), items.size() - unreviewedCount,
                unreviewedCount, canPublish);
    }

    /** 发布要求整条父级目录链均已核对且启用，缺任一级都不能进入正式稿。 */
    private static boolean parentChainReviewed(CourseOutlineItemEntity item,
            java.util.Map<Long, CourseOutlineItemEntity> byId) {
        Long parentId = item.getParentId();
        Set<Long> seen = new HashSet<>();
        while (parentId != null) {
            if (!seen.add(parentId)) {
                return false;
            }
            CourseOutlineItemEntity parent = byId.get(parentId);
            if (parent == null || !"ACTIVE".equals(parent.getStatus())
                    || !Boolean.TRUE.equals(parent.getAiReviewed())) {
                return false;
            }
            parentId = parent.getParentId();
        }
        return true;
    }

    private CourseOutlineItemEntity insertItem(Long versionId, Long parentId, String level, String name,
            int standardHours, int sortOrder, LocalDateTime now) {
        CourseOutlineItemEntity entity = new CourseOutlineItemEntity();
        entity.setCourseVersionId(versionId);
        entity.setParentId(parentId);
        entity.setLevel(level);
        entity.setName(name);
        entity.setStandardHours(standardHours);
        entity.setSortOrder(sortOrder);
        entity.setStatus("ACTIVE");
        entity.setAiReviewed(false);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            itemMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_OUTLINE_ITEM_NAME", "草案目录项重名：" + name);
        }
        return entity;
    }

    private String buildPayload(String versionCode, String name, List<String> topicHints, String inputVersion) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("versionCode", versionCode);
        payload.put("name", name);
        payload.put("topicHints", topicHints);
        payload.put("inputVersion", inputVersion == null ? CAPABILITY_VERSION : inputVersion);
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (RuntimeException ex) {
            return "{\"versionCode\":\"" + versionCode + "\"}";
        }
    }

    /** 剥掉 Markdown 代码块围栏，只保留第一个 { 到最后一个 } 之间的 JSON 主体。 */
    private static String stripCodeFence(String raw) {
        String text = raw.trim();
        if (text.startsWith("```")) {
            int firstNewline = text.indexOf('\n');
            if (firstNewline >= 0) {
                text = text.substring(firstNewline + 1);
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length() - 3);
            }
            text = text.trim();
        }
        int start = text.indexOf('{');
        int end = text.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return text.substring(start, end + 1);
        }
        return text;
    }

    private static List<String> normalizeTopicHints(List<String> hints) {
        if (hints == null || hints.isEmpty()) {
            return List.of("项目启动与需求拆解", "核心功能实现与验收");
        }
        List<String> result = new ArrayList<>();
        for (String hint : hints) {
            if (hint != null && !hint.isBlank()) {
                String trimmed = hint.trim();
                if (!result.contains(trimmed)) {
                    result.add(trimmed);
                }
            }
            if (result.size() >= 8) {
                break;
            }
        }
        if (result.isEmpty()) {
            return List.of("项目启动与需求拆解", "核心功能实现与验收");
        }
        return result;
    }

    private static OutlineItemView toItemView(CourseOutlineItemEntity entity) {
        return new OutlineItemView(
                String.valueOf(entity.getId()), String.valueOf(entity.getCourseVersionId()),
                entity.getParentId() == null ? null : String.valueOf(entity.getParentId()),
                entity.getLevel(), entity.getName(), entity.getCoreTechnology(),
                entity.getStandardHours(), entity.getSortOrder(), entity.getStatus(),
                Boolean.TRUE.equals(entity.getAiReviewed()));
    }

    private static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 不能为空");
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字");
        }
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private record DraftItem(String level, String name, int parentIndex, int sortOrder) {
    }

    private record IndexedItem(int index, DraftItem item) {
    }
}
