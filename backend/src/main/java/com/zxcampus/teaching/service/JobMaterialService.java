package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.service.LearningAssistanceService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.JobMatchRequest;
import com.zxcampus.teaching.dto.JobMatchView;
import com.zxcampus.teaching.dto.JobMaterialCandidateView;
import com.zxcampus.teaching.dto.JobMaterialRequest;
import com.zxcampus.teaching.dto.JobMaterialView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.CourseStudentProgressEntity;
import com.zxcampus.teaching.entity.JobMaterialEntity;
import com.zxcampus.teaching.entity.JobPositionEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.CourseStudentProgressMapper;
import com.zxcampus.teaching.mapper.JobMaterialMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 乙07 · S09：本人求职材料选择与结果页。
 * 只允许选择本人已学的课程进度和本人提交的作品，可随时移除；
 * 匹配可选择平台岗位或自填要求，结果只返回本人，交由丙07 服务返回依据与缺口。
 */
@Service
public class JobMaterialService {

    private static final String TYPE_COURSE_PROGRESS = "COURSE_PROGRESS";
    private static final String TYPE_SUBMISSION = "SUBMISSION";
    private static final Set<String> MATERIAL_TYPES = Set.of(TYPE_COURSE_PROGRESS, TYPE_SUBMISSION);

    private final JobMaterialMapper materialMapper;
    private final CourseStudentProgressMapper progressMapper;
    private final SubmissionMapper submissionMapper;
    private final AssignmentBatchMapper batchMapper;
    private final AcademicLookupMapper academicLookup;
    private final JobPositionService positionService;
    private final LearningAssistanceService learningAssistanceService;
    private final TeachingAccess access;

    public JobMaterialService(
            JobMaterialMapper materialMapper,
            CourseStudentProgressMapper progressMapper,
            SubmissionMapper submissionMapper,
            AssignmentBatchMapper batchMapper,
            AcademicLookupMapper academicLookup,
            JobPositionService positionService,
            LearningAssistanceService learningAssistanceService,
            TeachingAccess access) {
        this.materialMapper = materialMapper;
        this.progressMapper = progressMapper;
        this.submissionMapper = submissionMapper;
        this.batchMapper = batchMapper;
        this.academicLookup = academicLookup;
        this.positionService = positionService;
        this.learningAssistanceService = learningAssistanceService;
        this.access = access;
    }

    /** 可加入求职材料的候选项：本人已学课程进度与本人已提交作品。 */
    public List<JobMaterialCandidateView> catalog(PlatformUserPrincipal principal) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        List<JobMaterialCandidateView> candidates = new ArrayList<>();
        Map<Long, String> courseNames = new HashMap<>();
        Map<Long, AssignmentBatchEntity> batches = new HashMap<>();
        for (CourseStudentProgressEntity progress : progressMapper.selectList(
                Wrappers.lambdaQuery(CourseStudentProgressEntity.class)
                        .eq(CourseStudentProgressEntity::getStudentId, me.studentId())
                        .eq(CourseStudentProgressEntity::getLearnedFlag, true)
                        .orderByDesc(CourseStudentProgressEntity::getLearnedAt))) {
            Long courseVersionId = progress.getCourseVersionId();
            String courseName = courseNames.containsKey(courseVersionId)
                    ? courseNames.get(courseVersionId)
                    : academicLookup.findCourseVersionName(courseVersionId);
            courseNames.put(courseVersionId, courseName);
            candidates.add(new JobMaterialCandidateView(
                    TYPE_COURSE_PROGRESS,
                    String.valueOf(courseVersionId),
                    "课程已学：" + (courseName == null ? courseVersionId : courseName),
                    TeachingTime.format(progress.getLearnedAt())));
        }
        for (SubmissionEntity submission : submissionMapper.selectList(
                Wrappers.lambdaQuery(SubmissionEntity.class)
                        .eq(SubmissionEntity::getStudentId, me.studentId())
                        .orderByDesc(SubmissionEntity::getSubmittedAt))) {
            // 同一批次只查一次，避免一条作品一次批次查询。
            AssignmentBatchEntity batch = batches.containsKey(submission.getBatchId())
                    ? batches.get(submission.getBatchId())
                    : batchMapper.selectById(submission.getBatchId());
            batches.put(submission.getBatchId(), batch);
            String title = batch == null ? "批次 " + submission.getBatchId() : batch.getTitle();
            candidates.add(new JobMaterialCandidateView(
                    TYPE_SUBMISSION,
                    String.valueOf(submission.getId()),
                    title + " · V" + submission.getVersionNo(),
                    submission.getStatus() + " · " + TeachingTime.format(submission.getSubmittedAt())));
        }
        return candidates;
    }

    /** 已选材料，只返回本人。 */
    public List<JobMaterialView> myMaterials(PlatformUserPrincipal principal) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        return materialMapper.selectList(Wrappers.lambdaQuery(JobMaterialEntity.class)
                        .eq(JobMaterialEntity::getStudentId, me.studentId())
                        .isNull(JobMaterialEntity::getRemovedAt)
                        .orderByDesc(JobMaterialEntity::getCreatedAt))
                .stream().map(JobMaterialService::toView).toList();
    }

    /** 选入材料：校验归属与是否存在，重复选入保持一条；移除后重新选入会恢复。 */
    @Transactional
    public JobMaterialView select(PlatformUserPrincipal principal, JobMaterialRequest request) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        String materialType = request.materialType().trim().toUpperCase(Locale.ROOT);
        if (!MATERIAL_TYPES.contains(materialType)) {
            throw ApiException.badRequest("VALIDATION_ERROR",
                    "materialType 只能为 COURSE_PROGRESS 或 SUBMISSION");
        }
        String refId = request.refId().trim();
        String label = resolveLabel(me.studentId(), materialType, refId);
        JobMaterialEntity existing = materialMapper.selectOne(Wrappers.lambdaQuery(JobMaterialEntity.class)
                .eq(JobMaterialEntity::getStudentId, me.studentId())
                .eq(JobMaterialEntity::getMaterialType, materialType)
                .eq(JobMaterialEntity::getRefId, refId)
                .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        if (existing != null) {
            // updateById 默认忽略 null 字段，恢复被移除的材料必须显式把 removed_at 置空。
            materialMapper.update(null, Wrappers.lambdaUpdate(JobMaterialEntity.class)
                    .eq(JobMaterialEntity::getId, existing.getId())
                    .set(JobMaterialEntity::getLabel, label)
                    .set(JobMaterialEntity::getRemovedAt, null)
                    .set(JobMaterialEntity::getUpdatedAt, now));
            existing.setLabel(label);
            existing.setRemovedAt(null);
            existing.setUpdatedAt(now);
            return toView(existing);
        }
        JobMaterialEntity entity = new JobMaterialEntity();
        entity.setStudentId(me.studentId());
        entity.setMaterialType(materialType);
        entity.setRefId(refId);
        entity.setLabel(label);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            materialMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(org.springframework.http.HttpStatus.CONFLICT,
                    "JOB_MATERIAL_CONFLICT", "材料已被其他操作加入，请刷新后重试");
        }
        return toView(entity);
    }

    /** 移除材料后不再进入后续匹配；已生成的结果保留当时的材料清单。 */
    @Transactional
    public void remove(PlatformUserPrincipal principal, String materialIdText) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        JobMaterialEntity entity = materialMapper.selectById(TeachingIds.parse(materialIdText, "materialId"));
        if (entity == null) {
            throw ApiException.notFound("JOB_MATERIAL_NOT_FOUND", "未找到该求职材料");
        }
        if (!me.studentId().equals(entity.getStudentId())) {
            throw TeachingAccess.forbidden("NOT_MATERIAL_OWNER", "只能移除本人的求职材料");
        }
        if (entity.getRemovedAt() != null) {
            return;
        }
        entity.setRemovedAt(LocalDateTime.now(ZoneOffset.UTC));
        entity.setUpdatedAt(entity.getRemovedAt());
        materialMapper.updateById(entity);
    }

    /**
     * 岗位匹配：可使用平台岗位或自填要求；缺少岗位要求时提示补充。
     * 只用本次仍在选择中的材料，结果由丙07 服务返回并只返回本人。
     */
    @Transactional
    public JobMatchView match(PlatformUserPrincipal principal, JobMatchRequest request) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        List<JobMaterialEntity> selected = requireSelectedMaterials(me.studentId(), request.materialIds());
        Long positionId = TeachingIds.parseOptional(request.positionId(), "positionId");
        String jobRequirement = TeachingIds.blankToNull(request.jobRequirement());
        JobPositionEntity position = positionId == null ? null : positionService.requireEnabled(String.valueOf(positionId));
        if (position == null && jobRequirement == null) {
            throw ApiException.badRequest("JOB_REQUIREMENT_MISSING",
                    "请选择平台岗位或填写岗位要求后再发起匹配");
        }
        List<String> labels = selected.stream().map(JobMaterialEntity::getLabel).toList();
        LearningAssistResultView result = learningAssistanceService.jobMatch(new LearningAssistRequest(
                String.valueOf(me.studentId()), String.valueOf(me.studentId()),
                position == null ? null : String.valueOf(position.getId()),
                jobRequirement, labels, null));
        return toMatchView(result);
    }

    /**
     * 校验本次选用的材料：必须属于当前学生且未被移除，按入参顺序去重。
     * 岗位匹配与 3.16 其他辅助服务（答疑/面试/简历）共用同一口径。
     */
    public List<JobMaterialEntity> requireSelectedMaterials(Long studentId, List<String> materialIds) {
        List<JobMaterialEntity> selected = new ArrayList<>();
        Set<Long> seen = new LinkedHashSet<>();
        for (String materialIdText : materialIds) {
            Long materialId = TeachingIds.parse(materialIdText, "materialId");
            if (!seen.add(materialId)) {
                continue;
            }
            JobMaterialEntity material = materialMapper.selectById(materialId);
            if (material == null || !studentId.equals(material.getStudentId())
                    || material.getRemovedAt() != null) {
                throw TeachingAccess.forbidden("MATERIAL_NOT_SELECTED",
                        "所选材料不存在或已移除，请刷新后重新选择");
            }
            selected.add(material);
        }
        if (selected.isEmpty()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "至少选择一项材料（仅使用选定材料）");
        }
        return selected;
    }

    /** 本人的求职辅助结果（只返回本人，按时间倒序）。 */
    public List<JobMatchView> myMatches(PlatformUserPrincipal principal) {
        TeachingAccess.StudentIdentity me = access.requireStudent(principal);
        return learningAssistanceService.listRecords(
                        String.valueOf(me.studentId()), String.valueOf(me.studentId())).stream()
                .filter(result -> "JOB_MATCH".equals(result.serviceType()))
                .map(this::toMatchView)
                .toList();
    }

    private JobMatchView toMatchView(LearningAssistResultView result) {
        JobPositionEntity position = result.positionRef() == null
                ? null
                : positionService.findById(result.positionRef()).orElse(null);
        return new JobMatchView(
                result.id(),
                result.positionRef(),
                position == null ? null : position.getTitle(),
                position == null ? null : position.getSource(),
                result.jobRequirement(),
                result.selectedMaterials(),
                result.resultText(),
                result.evidenceBasis(),
                result.evidenceGaps(),
                result.simulated(),
                result.createdAt());
    }

    private String resolveLabel(Long studentId, String materialType, String refId) {
        if (TYPE_COURSE_PROGRESS.equals(materialType)) {
            Long courseVersionId = TeachingIds.parse(refId, "refId");
            CourseStudentProgressEntity progress = progressMapper.selectOne(
                    Wrappers.lambdaQuery(CourseStudentProgressEntity.class)
                            .eq(CourseStudentProgressEntity::getStudentId, studentId)
                            .eq(CourseStudentProgressEntity::getCourseVersionId, courseVersionId)
                            .eq(CourseStudentProgressEntity::getLearnedFlag, true)
                            .last("LIMIT 1"));
            if (progress == null) {
                throw TeachingAccess.forbidden("MATERIAL_NOT_OWNED",
                        "只能选择本人已学的课程进度作为求职材料");
            }
            String courseName = academicLookup.findCourseVersionName(courseVersionId);
            return "课程已学：" + (courseName == null ? courseVersionId : courseName);
        }
        Long submissionId = TeachingIds.parse(refId, "refId");
        SubmissionEntity submission = submissionMapper.selectById(submissionId);
        if (submission == null) {
            throw ApiException.notFound("SUBMISSION_NOT_FOUND", "未找到该作品提交");
        }
        if (!studentId.equals(submission.getStudentId())) {
            throw TeachingAccess.forbidden("MATERIAL_NOT_OWNED", "只能选择本人提交的作品作为求职材料");
        }
        AssignmentBatchEntity batch = batchMapper.selectById(submission.getBatchId());
        String title = batch == null ? "批次 " + submission.getBatchId() : batch.getTitle();
        return title + " · V" + submission.getVersionNo();
    }

    private static JobMaterialView toView(JobMaterialEntity entity) {
        return new JobMaterialView(
                String.valueOf(entity.getId()), entity.getMaterialType(), entity.getRefId(),
                entity.getLabel(), TeachingTime.toView(entity.getCreatedAt()));
    }
}
