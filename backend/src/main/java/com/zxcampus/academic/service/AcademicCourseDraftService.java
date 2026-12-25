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
import com.zxcampus.insight.dto.CreateAiInvocationRequest;
import com.zxcampus.insight.service.AiInvocationService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 甲07：课程草案生成与人工核对入稿。
 *
 * <p>草案由 AI 能力 `COURSE_OUTLINE_DRAFT` 生成并写入调用追溯（bizType=COURSE_DRAFT），
 * 所有草案课题先标记 ai_reviewed=0；整稿发布按既有规则排除未核对课题，
 * 只有经过人工核对（ai_reviewed=1）的 LESSON 才能进入正式稿。
 */
@Service
public class AcademicCourseDraftService {

    private static final String CAPABILITY_CODE = "COURSE_OUTLINE_DRAFT";
    private static final String CAPABILITY_VERSION = "v1";

    private final CourseVersionMapper versionMapper;
    private final CourseOutlineItemMapper itemMapper;
    private final AiInvocationService aiInvocationService;

    public AcademicCourseDraftService(CourseVersionMapper versionMapper, CourseOutlineItemMapper itemMapper,
            AiInvocationService aiInvocationService) {
        this.versionMapper = versionMapper;
        this.itemMapper = itemMapper;
        this.aiInvocationService = aiInvocationService;
    }

    @Transactional
    public CourseDraftView generateCourseDraft(CourseDraftRequest request) {
        String versionCode = request.versionCode().trim();
        if (versionMapper.selectCount(Wrappers.lambdaQuery(CourseVersionEntity.class)
                .eq(CourseVersionEntity::getVersionCode, versionCode)) > 0) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在");
        }
        List<String> topicHints = normalizeTopicHints(request.topicHints());
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        CourseVersionEntity version = new CourseVersionEntity();
        version.setVersionCode(versionCode);
        version.setName(request.name().trim());
        version.setStatus("DRAFT");
        version.setCreatedAt(now);
        version.setUpdatedAt(now);
        try {
            versionMapper.insert(version);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_COURSE_VERSION_CODE", "课程版本编码已存在");
        }

        String payload = "{\"versionCode\":\"" + versionCode + "\",\"name\":\"" + request.name().trim()
                + "\",\"topicHints\":" + toJsonArray(topicHints) + "}";
        AiInvocationDetailView invocation = aiInvocationService.create(new CreateAiInvocationRequest(
                "COURSE_DRAFT", versionCode, CAPABILITY_CODE, CAPABILITY_VERSION,
                request.inputVersion(), request.initiatorId(),
                "academic_course_version/" + version.getId(), payload));

        List<OutlineItemView> created = new ArrayList<>();
        CourseOutlineItemEntity stage = insertItem(version.getId(), null, "STAGE",
                "草案-" + request.name().trim(), 2, 0, now);
        created.add(toItemView(stage));
        int sortOrder = 1;
        for (String topic : topicHints) {
            CourseOutlineItemEntity topicItem = insertItem(version.getId(), stage.getId(), "TOPIC",
                    topic, 2, sortOrder++, now);
            CourseOutlineItemEntity chapter = insertItem(version.getId(), topicItem.getId(), "CHAPTER",
                    topic + "·基础章节", 2, sortOrder++, now);
            CourseOutlineItemEntity lesson = insertItem(version.getId(), chapter.getId(), "LESSON",
                    topic + "·课题草案", 2, sortOrder++, now);
            created.add(toItemView(topicItem));
            created.add(toItemView(chapter));
            created.add(toItemView(lesson));
        }
        return new CourseDraftView(
                String.valueOf(version.getId()), versionCode,
                invocation.invocation().id(), invocation.taskId(),
                invocation.invocation().simulated(), created.size(), created);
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

    private static String toJsonArray(List<String> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(values.get(i).replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
        }
        return sb.append(']').toString();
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
}
