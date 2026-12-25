package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.LessonMaterialRequest;
import com.zxcampus.teaching.dto.LessonPrepCreateRequest;
import com.zxcampus.teaching.dto.LessonPrepView;
import com.zxcampus.teaching.entity.LessonMaterialEntity;
import com.zxcampus.teaching.entity.LessonPrepEntity;
import com.zxcampus.teaching.entity.LessonReviewEntity;
import com.zxcampus.teaching.mapper.LessonMaterialMapper;
import com.zxcampus.teaching.mapper.LessonPrepMapper;
import com.zxcampus.teaching.mapper.LessonReviewMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 甲06：备课与资料确认。
 * 一个班级一份备课包；每次上传形成新版本，送审记录送审版快照并生成缺项/质量建议，
 * 老师确认后形成确认版；确认版形成后再送审产生的建议标记迟到，不改写确认版。
 */
@Service
public class LessonPrepService {

    private static final Set<String> MATERIAL_TYPES = Set.of("LESSON_PLAN", "DOC", "SLIDE", "OTHER");
    private static final Map<String, String> TYPE_LABELS = Map.of(
            "LESSON_PLAN", "教案",
            "DOC", "文档",
            "SLIDE", "课件",
            "OTHER", "其他");
    private static final List<String> DEFAULT_REQUIRED = List.of("LESSON_PLAN", "SLIDE");
    private static final String STATUS_DRAFT = "DRAFT";
    private static final String STATUS_SUBMITTED = "SUBMITTED";
    private static final String STATUS_CONFIRMED = "CONFIRMED";

    private final LessonPrepMapper prepMapper;
    private final LessonMaterialMapper materialMapper;
    private final LessonReviewMapper reviewMapper;
    private final TeachingAccess access;

    public LessonPrepService(
            LessonPrepMapper prepMapper,
            LessonMaterialMapper materialMapper,
            LessonReviewMapper reviewMapper,
            TeachingAccess access) {
        this.prepMapper = prepMapper;
        this.materialMapper = materialMapper;
        this.reviewMapper = reviewMapper;
        this.access = access;
    }

    public LessonPrepView get(PlatformUserPrincipal principal, String classId) {
        Long cls = TeachingIds.parse(classId, "classId");
        requireRead(principal, cls);
        LessonPrepEntity prep = findByClass(cls);
        if (prep == null) {
            throw ApiException.notFound("PREP_NOT_FOUND", "该班级尚未创建备课包");
        }
        return toView(prep);
    }

    @Transactional
    public LessonPrepView save(PlatformUserPrincipal principal, LessonPrepCreateRequest request) {
        Long teacherId = access.requireTeacher(principal);
        Long classId = TeachingIds.parse(request.classId(), "classId");
        access.requireClassTeacher(principal, classId);
        List<String> required = normalizeRequired(request.requiredTypes());
        LocalDateTime now = now();
        LessonPrepEntity prep = findByClass(classId);
        if (prep == null) {
            prep = new LessonPrepEntity();
            prep.setPrepNo(nextPrepNo());
            prep.setClassId(classId);
            prep.setTeacherId(teacherId);
            prep.setTitle(request.title().trim());
            prep.setRequiredTypes(String.join(",", required));
            prep.setStatus(STATUS_DRAFT);
            prep.setVersion(0);
            prep.setCreatedBy(teacherId);
            prep.setCreatedAt(now);
            prep.setUpdatedAt(now);
            try {
                prepMapper.insert(prep);
            } catch (DataIntegrityViolationException ex) {
                throw ApiException.badRequest("DUPLICATE_PREP", "该班级的备课包已存在，请刷新后重试");
            }
        } else {
            prep.setTitle(request.title().trim());
            prep.setRequiredTypes(String.join(",", required));
            prep.setUpdatedBy(teacherId);
            prep.setUpdatedAt(now);
            prepMapper.updateById(prep);
        }
        return toView(prep);
    }

    @Transactional
    public LessonPrepView upload(PlatformUserPrincipal principal, String prepId, LessonMaterialRequest request) {
        Long teacherId = access.requireTeacher(principal);
        LessonPrepEntity prep = requirePrep(prepId);
        access.requireClassTeacher(principal, prep.getClassId());
        String type = normalizeType(request.materialType());
        LocalDateTime now = now();
        int nextVersion = latestVersion(prep.getId(), type) + 1;
        LessonMaterialEntity material = new LessonMaterialEntity();
        material.setPrepId(prep.getId());
        material.setMaterialType(type);
        material.setFileId(TeachingIds.parseOptional(request.fileId(), "fileId"));
        material.setFileName(request.fileName().trim());
        material.setVersionNo(nextVersion);
        material.setUploadedBy(teacherId);
        material.setUploadedAt(now);
        try {
            materialMapper.insert(material);
        } catch (DataIntegrityViolationException ex) {
            // 同一资料类型并发上传时版本号撞唯一键：提示刷新重试，而不是把 500 抛给前端
            throw ApiException.conflict("VERSION_CONFLICT", "资料版本号已被占用，请刷新后重试");
        }
        prep.setUpdatedBy(teacherId);
        prep.setUpdatedAt(now);
        prepMapper.updateById(prep);
        return toView(prep);
    }

    @Transactional
    public LessonPrepView submit(PlatformUserPrincipal principal, String prepId) {
        Long teacherId = access.requireTeacher(principal);
        LessonPrepEntity prep = requirePrep(prepId);
        access.requireClassTeacher(principal, prep.getClassId());
        List<LessonMaterialEntity> materials = listMaterials(prep.getId());
        Map<String, LessonMaterialEntity> latest = latestByType(materials);
        List<String> required = requiredTypes(prep);
        boolean hasConfirmed = prep.getConfirmedSnapshot() != null;
        int lateFlag = hasConfirmed ? 1 : 0;
        LocalDateTime now = now();

        List<LessonReviewEntity> reviews = new ArrayList<>();
        for (String type : required) {
            String label = TYPE_LABELS.getOrDefault(type, type);
            LessonMaterialEntity material = latest.get(type);
            if (material == null) {
                reviews.add(review(prep.getId(), null, "MISSING", "缺少「" + label + "」类资料，请补齐后重新送审", lateFlag, now));
            } else if (material.getFileId() == null) {
                reviews.add(review(prep.getId(), material.getId(), "QUALITY",
                        "「" + label + "」第 " + material.getVersionNo() + " 版未挂附件文件，请确认是否需要重新上传", lateFlag, now));
            }
        }
        for (String type : MATERIAL_TYPES) {
            long count = materials.stream().filter(m -> type.equals(m.getMaterialType())).count();
            if (count > 1) {
                LessonMaterialEntity newest = latest.get(type);
                reviews.add(review(prep.getId(), newest == null ? null : newest.getId(), "QUALITY",
                        "「" + TYPE_LABELS.getOrDefault(type, type) + "」已有 " + count
                                + " 个版本，本次送审以第 " + newest.getVersionNo() + " 版为准，旧版保留可查",
                        lateFlag, now));
            }
        }
        if (!reviews.isEmpty()) {
            reviews.forEach(reviewMapper::insert);
        }

        Map<String, Long> snapshot = new LinkedHashMap<>();
        for (String type : required) {
            LessonMaterialEntity material = latest.get(type);
            if (material != null) {
                snapshot.put(type, material.getId());
            }
        }
        prep.setStatus(STATUS_SUBMITTED);
        prep.setSubmittedAt(now);
        prep.setSubmittedSnapshot(writeSnapshot(snapshot));
        prep.setUpdatedBy(teacherId);
        prep.setUpdatedAt(now);
        prepMapper.updateById(prep);
        return toView(prep);
    }

    @Transactional
    public LessonPrepView confirm(PlatformUserPrincipal principal, String prepId) {
        Long teacherId = access.requireTeacher(principal);
        LessonPrepEntity prep = requirePrep(prepId);
        access.requireClassTeacher(principal, prep.getClassId());
        if (!STATUS_SUBMITTED.equals(prep.getStatus()) || prep.getSubmittedSnapshot() == null) {
            throw ApiException.badRequest("PREP_NOT_SUBMITTED", "材料送审后才能确认归档");
        }
        List<String> missing = requiredTypes(prep).stream()
                .filter(type -> !readSnapshot(prep.getSubmittedSnapshot()).containsKey(type))
                .toList();
        if (!missing.isEmpty()) {
            String labels = missing.stream().map(type -> TYPE_LABELS.getOrDefault(type, type)).reduce((a, b) -> a + "、" + b).orElse("");
            throw ApiException.badRequest("PREP_MATERIALS_INCOMPLETE",
                    "必交资料未齐（缺少：" + labels + "），补齐并重新送审后才能确认归档");
        }
        LocalDateTime now = now();
        prep.setStatus(STATUS_CONFIRMED);
        prep.setConfirmedAt(now);
        prep.setConfirmedSnapshot(prep.getSubmittedSnapshot());
        prep.setUpdatedBy(teacherId);
        prep.setUpdatedAt(now);
        prepMapper.updateById(prep);
        return toView(prep);
    }

    public List<LessonPrepView.ReviewView> reviews(PlatformUserPrincipal principal, String prepId) {
        LessonPrepEntity prep = requirePrep(prepId);
        requireRead(principal, prep.getClassId());
        return listReviews(prep.getId());
    }

    private void requireRead(PlatformUserPrincipal principal, Long classId) {
        if (access.isAdmin(principal)) {
            return;
        }
        access.requireClassTeacher(principal, classId);
    }

    private LessonPrepEntity findByClass(Long classId) {
        return prepMapper.selectOne(Wrappers.<LessonPrepEntity>lambdaQuery()
                .eq(LessonPrepEntity::getClassId, classId)
                .last("LIMIT 1"));
    }

    private LessonPrepEntity requirePrep(String prepId) {
        Long id = TeachingIds.parse(prepId, "prepId");
        LessonPrepEntity prep = prepMapper.selectById(id);
        if (prep == null) {
            throw ApiException.notFound("PREP_NOT_FOUND", "未找到该备课包");
        }
        return prep;
    }

    private List<LessonMaterialEntity> listMaterials(Long prepId) {
        return materialMapper.selectList(Wrappers.<LessonMaterialEntity>lambdaQuery()
                .eq(LessonMaterialEntity::getPrepId, prepId)
                .orderByAsc(LessonMaterialEntity::getUploadedAt)
                .orderByAsc(LessonMaterialEntity::getId));
    }

    private int latestVersion(Long prepId, String type) {
        return materialMapper.selectList(Wrappers.<LessonMaterialEntity>lambdaQuery()
                        .eq(LessonMaterialEntity::getPrepId, prepId)
                        .eq(LessonMaterialEntity::getMaterialType, type))
                .stream()
                .mapToInt(LessonMaterialEntity::getVersionNo)
                .max()
                .orElse(0);
    }

    private Map<String, LessonMaterialEntity> latestByType(List<LessonMaterialEntity> materials) {
        Map<String, LessonMaterialEntity> latest = new LinkedHashMap<>();
        materials.stream()
                .sorted(Comparator.comparing(LessonMaterialEntity::getVersionNo))
                .forEach(m -> latest.put(m.getMaterialType(), m));
        return latest;
    }

    private List<String> requiredTypes(LessonPrepEntity prep) {
        return normalizeRequired(splitCsv(prep.getRequiredTypes()));
    }

    private List<String> normalizeRequired(List<String> values) {
        List<String> result = new ArrayList<>();
        if (values != null) {
            for (String value : values) {
                if (value == null || value.isBlank()) {
                    continue;
                }
                String type = value.trim().toUpperCase();
                if (!MATERIAL_TYPES.contains(type)) {
                    throw ApiException.badRequest("VALIDATION_ERROR", "未知的必交资料类型：" + value);
                }
                if (!result.contains(type)) {
                    result.add(type);
                }
            }
        }
        return result.isEmpty() ? new ArrayList<>(DEFAULT_REQUIRED) : result;
    }

    private String normalizeType(String value) {
        String type = value == null ? "" : value.trim().toUpperCase();
        if (!MATERIAL_TYPES.contains(type)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "materialType 必须为 LESSON_PLAN / DOC / SLIDE / OTHER");
        }
        return type;
    }

    private List<String> splitCsv(String value) {
        List<String> result = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return result;
        }
        for (String part : value.split(",")) {
            if (!part.isBlank()) {
                result.add(part.trim());
            }
        }
        return result;
    }

    /** 统一到毫秒：DB 列是 DATETIME(3)，查询参数若带纳秒会漏掉本轮刚写入的评审（CI 间歇失败根因）。 */
    private LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
    }

    private LessonReviewEntity review(Long prepId, Long materialId, String type, String content, int late, LocalDateTime now) {
        LessonReviewEntity review = new LessonReviewEntity();
        review.setPrepId(prepId);
        review.setMaterialId(materialId);
        review.setReviewType(type);
        review.setContent(content.length() > 500 ? content.substring(0, 500) : content);
        review.setLate(late);
        review.setCreatedAt(now);
        return review;
    }

    /** 快照只有「资料类型 -> 资料编号」，手写 JSON，不引额外序列化依赖。 */
    private String writeSnapshot(Map<String, Long> snapshot) {
        StringBuilder json = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Long> entry : snapshot.entrySet()) {
            if (!first) {
                json.append(',');
            }
            json.append('"').append(entry.getKey()).append("\":").append(entry.getValue());
            first = false;
        }
        return json.append('}').toString();
    }

    private Map<String, String> readSnapshot(String snapshot) {
        Map<String, String> result = new LinkedHashMap<>();
        if (snapshot == null || snapshot.isBlank()) {
            return result;
        }
        String body = snapshot.trim();
        if (body.startsWith("{")) {
            body = body.substring(1);
        }
        if (body.endsWith("}")) {
            body = body.substring(0, body.length() - 1);
        }
        for (String pair : body.split(",")) {
            int colon = pair.indexOf(':');
            if (colon < 0) {
                continue;
            }
            String type = pair.substring(0, colon).trim().replace("\"", "");
            String materialId = pair.substring(colon + 1).trim().replace("\"", "");
            if (!type.isEmpty() && !materialId.isEmpty()) {
                result.put(type, materialId);
            }
        }
        return result;
    }

    private String nextPrepNo() {
        String date = DateTimeFormatter.ofPattern("yyyyMMdd").format(LocalDateTime.now(TeachingTime.DISPLAY_ZONE));
        long count = prepMapper.selectCount(Wrappers.<LessonPrepEntity>lambdaQuery()
                .likeRight(LessonPrepEntity::getPrepNo, "BP-" + date));
        return "BP-" + date + "-" + String.format("%03d", count + 1);
    }

    private LessonPrepView toView(LessonPrepEntity prep) {
        List<LessonMaterialEntity> materials = listMaterials(prep.getId());
        Map<String, LessonMaterialEntity> latest = latestByType(materials);
        Map<String, LessonPrepView.MaterialView> latestView = new LinkedHashMap<>();
        latest.forEach((type, material) -> latestView.put(type, toMaterialView(material)));
        return new LessonPrepView(
                TeachingIds.str(prep.getId()),
                prep.getPrepNo(),
                TeachingIds.str(prep.getClassId()),
                TeachingIds.str(prep.getTeacherId()),
                prep.getTitle(),
                prep.getStatus(),
                requiredTypes(prep),
                materials.stream().map(this::toMaterialView).toList(),
                latestView,
                readSnapshot(prep.getSubmittedSnapshot()),
                readSnapshot(prep.getConfirmedSnapshot()),
                latestReviewBatch(prep.getId(), prep.getSubmittedAt()),
                TeachingTime.format(prep.getSubmittedAt()),
                TeachingTime.format(prep.getConfirmedAt()),
                TeachingTime.format(prep.getUpdatedAt()));
    }

    /**
     * 详情里的建议只返回「最近一次送审」这一轮产生的批次，保证建议回到对应送审版；
     * 本轮没有产生建议时返回空，而不是回退到上一轮旧建议。历史建议通过
     * GET /lesson-preps/{prepId}/reviews 全量查询。
     */
    private List<LessonPrepView.ReviewView> latestReviewBatch(Long prepId, LocalDateTime submittedAt) {
        if (submittedAt == null) {
            return List.of();
        }
        return reviewMapper.selectList(Wrappers.<LessonReviewEntity>lambdaQuery()
                        .eq(LessonReviewEntity::getPrepId, prepId)
                        .ge(LessonReviewEntity::getCreatedAt, submittedAt)
                        .orderByAsc(LessonReviewEntity::getCreatedAt)
                        .orderByAsc(LessonReviewEntity::getId))
                .stream()
                .map(this::toReviewView)
                .toList();
    }

    private List<LessonPrepView.ReviewView> listReviews(Long prepId) {
        return reviewMapper.selectList(Wrappers.<LessonReviewEntity>lambdaQuery()
                        .eq(LessonReviewEntity::getPrepId, prepId)
                        .orderByAsc(LessonReviewEntity::getCreatedAt)
                        .orderByAsc(LessonReviewEntity::getId))
                .stream()
                .map(this::toReviewView)
                .toList();
    }

    private LessonPrepView.ReviewView toReviewView(LessonReviewEntity review) {
        return new LessonPrepView.ReviewView(
                TeachingIds.str(review.getId()),
                review.getReviewType(),
                review.getContent(),
                review.getLate() != null && review.getLate() == 1,
                TeachingIds.str(review.getMaterialId()),
                TeachingTime.format(review.getCreatedAt()));
    }

    private LessonPrepView.MaterialView toMaterialView(LessonMaterialEntity material) {
        return new LessonPrepView.MaterialView(
                TeachingIds.str(material.getId()),
                material.getMaterialType(),
                TYPE_LABELS.getOrDefault(material.getMaterialType(), material.getMaterialType()),
                material.getFileName(),
                TeachingIds.str(material.getFileId()),
                material.getVersionNo() == null ? 0 : material.getVersionNo(),
                TeachingTime.format(material.getUploadedAt()));
    }
}
