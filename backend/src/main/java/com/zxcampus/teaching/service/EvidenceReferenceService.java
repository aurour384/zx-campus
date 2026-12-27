package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.EvidenceReferenceView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.SessionRecordEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.SessionRecordMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 丙02 · 3.14 教学监督的证据引用（A17/A18/T12）。
 *
 * <p>把乙侧可复核的授课记录、提交版本与审核结论整理成统一引用编号，
 * 供 insight 监督问题（record_ref）与改进证据（evidence_ref）直接引用；
 * 编号规则见 docs/teaching/证据引用规范_D4.md。
 */
@Service
public class EvidenceReferenceService {

    /** 关联原记录类型，与 insight_teaching_issue.record_type 取值保持一致。 */
    public static final String TYPE_TEACHING_RECORD = "TEACHING_RECORD";
    public static final String TYPE_SUBMISSION_VERSION = "SUBMISSION_VERSION";
    public static final String TYPE_FEEDBACK = "FEEDBACK";

    public static final String REF_PREFIX_RECORD = "TR-RECORD-";
    public static final String REF_PREFIX_SUBMISSION = "TR-SUBMISSION-";
    public static final String REF_PREFIX_REVIEW = "TR-REVIEW-";

    private static final Set<String> RECORD_TYPES =
            Set.of(TYPE_TEACHING_RECORD, TYPE_SUBMISSION_VERSION, TYPE_FEEDBACK);
    private static final int DEFAULT_LIMIT = 50;
    private static final int MAX_LIMIT = 200;
    private static final int SUMMARY_MAX = 200;

    private final SessionRecordMapper sessionRecordMapper;
    private final SubmissionMapper submissionMapper;
    private final SubmissionReviewMapper reviewMapper;
    private final AssignmentBatchMapper batchMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;

    public EvidenceReferenceService(
            SessionRecordMapper sessionRecordMapper,
            SubmissionMapper submissionMapper,
            SubmissionReviewMapper reviewMapper,
            AssignmentBatchMapper batchMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access) {
        this.sessionRecordMapper = sessionRecordMapper;
        this.submissionMapper = submissionMapper;
        this.reviewMapper = reviewMapper;
        this.batchMapper = batchMapper;
        this.academicLookup = academicLookup;
        this.access = access;
    }

    /**
     * 按班级/场次/批次/学生/类型筛选可引用证据；教师限定班级范围，管理员全量。
     */
    @Transactional(readOnly = true)
    public List<EvidenceReferenceView> list(
            PlatformUserPrincipal principal,
            String classIdText,
            String sessionIdText,
            String batchIdText,
            String studentIdText,
            String typeText,
            int limit) {
        access.requireTeacherOrAdmin(principal);
        boolean admin = access.isAdmin(principal);
        Long classId = TeachingIds.parseOptional(classIdText, "classId");
        if (classId != null && !admin) {
            access.requireClassTeacher(principal, classId);
        }
        List<Long> classIds;
        if (classId != null) {
            classIds = List.of(classId);
        } else if (admin) {
            classIds = null;
        } else {
            classIds = access.accessibleClassIds(principal);
        }
        if (classIds != null && classIds.isEmpty()) {
            return List.of();
        }
        Long sessionId = TeachingIds.parseOptional(sessionIdText, "sessionId");
        Long batchId = TeachingIds.parseOptional(batchIdText, "batchId");
        Long studentId = TeachingIds.parseOptional(studentIdText, "studentId");
        String type = normalizeType(typeText);
        int size = limit <= 0 ? DEFAULT_LIMIT : Math.min(limit, MAX_LIMIT);

        Map<Long, AssignmentBatchEntity> batches = loadBatches(classIds, batchId);
        if (batchId != null && batches.isEmpty()) {
            return List.of();
        }
        if (batchId != null && classIds != null) {
            AssignmentBatchEntity batch = batches.values().iterator().next();
            if (!classIds.contains(batch.getClassId())) {
                throw TeachingAccess.forbidden("NOT_CLASS_TEACHER", "无权查看其他班级的作业批次");
            }
        }

        List<EvidenceReferenceView> items = new ArrayList<>();
        if ((type == null || TYPE_TEACHING_RECORD.equals(type)) && studentId == null) {
            appendRecords(items, classIds, sessionId);
        }
        if (type == null || TYPE_SUBMISSION_VERSION.equals(type)) {
            appendSubmissions(items, classIds, batchId, studentId);
        }
        if ((type == null || TYPE_FEEDBACK.equals(type)) && !batches.isEmpty()) {
            appendReviews(items, batches, studentId);
        }
        items.sort(Comparator.comparing(
                EvidenceReferenceView::occurredAt, Comparator.nullsLast(Comparator.reverseOrder())));
        return items.stream().limit(size).toList();
    }

    private void appendRecords(List<EvidenceReferenceView> items, List<Long> classIds, Long sessionId) {
        var query = Wrappers.lambdaQuery(SessionRecordEntity.class);
        if (classIds != null) {
            query.in(SessionRecordEntity::getClassId, classIds);
        }
        if (sessionId != null) {
            query.eq(SessionRecordEntity::getSessionId, sessionId);
        }
        query.orderByDesc(SessionRecordEntity::getActualEndAt);
        for (SessionRecordEntity record : sessionRecordMapper.selectList(query)) {
            items.add(new EvidenceReferenceView(
                    REF_PREFIX_RECORD + record.getId(),
                    TYPE_TEACHING_RECORD,
                    String.valueOf(record.getId()),
                    String.valueOf(record.getClassId()),
                    null,
                    null,
                    String.valueOf(record.getSessionId()),
                    "场次 " + record.getSessionId() + " 授课记录",
                    summary(record.getActualContent(), record.getProgressNote()),
                    TeachingTime.toView(orElse(record.getActualEndAt(), record.getCreatedAt())),
                    "/api/v1/teaching/sessions/" + record.getSessionId() + "/records"));
        }
    }

    private void appendSubmissions(
            List<EvidenceReferenceView> items, List<Long> classIds, Long batchId, Long studentId) {
        var query = Wrappers.lambdaQuery(SubmissionEntity.class);
        if (classIds != null) {
            query.in(SubmissionEntity::getClassId, classIds);
        }
        if (batchId != null) {
            query.eq(SubmissionEntity::getBatchId, batchId);
        }
        if (studentId != null) {
            query.eq(SubmissionEntity::getStudentId, studentId);
        }
        query.orderByDesc(SubmissionEntity::getSubmittedAt);
        Map<Long, String> studentNames = new HashMap<>();
        Map<Long, AssignmentBatchEntity> batches = new LinkedHashMap<>();
        for (SubmissionEntity submission : submissionMapper.selectList(query)) {
            AssignmentBatchEntity batch = batches.computeIfAbsent(
                    submission.getBatchId(), batchMapper::selectById);
            String studentName = studentNames.computeIfAbsent(
                    submission.getStudentId(), academicLookup::findStudentName);
            String batchTitle = batch == null ? "批次 " + submission.getBatchId() : batch.getTitle();
            items.add(new EvidenceReferenceView(
                    REF_PREFIX_SUBMISSION + submission.getId(),
                    TYPE_SUBMISSION_VERSION,
                    String.valueOf(submission.getId()),
                    String.valueOf(submission.getClassId()),
                    String.valueOf(submission.getStudentId()),
                    String.valueOf(submission.getBatchId()),
                    null,
                    batchTitle + " · V" + submission.getVersionNo(),
                    summary("学生 " + (studentName == null ? submission.getStudentId() : studentName)
                            + " 提交，状态 " + submission.getStatus(), submission.getSummary()),
                    TeachingTime.toView(submission.getSubmittedAt()),
                    detailPath(submission.getBatchId(), submission.getId())));
        }
    }

    private void appendReviews(
            List<EvidenceReferenceView> items,
            Map<Long, AssignmentBatchEntity> batches,
            Long studentId) {
        var query = Wrappers.lambdaQuery(SubmissionReviewEntity.class)
                .in(SubmissionReviewEntity::getBatchId, batches.keySet())
                .orderByDesc(SubmissionReviewEntity::getReviewedAt);
        if (studentId != null) {
            query.eq(SubmissionReviewEntity::getStudentId, studentId);
        }
        Map<Long, String> studentNames = new HashMap<>();
        for (SubmissionReviewEntity review : reviewMapper.selectList(query)) {
            AssignmentBatchEntity batch = batches.get(review.getBatchId());
            String batchTitle = batch == null ? "批次 " + review.getBatchId() : batch.getTitle();
            String studentName = studentNames.computeIfAbsent(
                    review.getStudentId(), academicLookup::findStudentName);
            items.add(new EvidenceReferenceView(
                    REF_PREFIX_REVIEW + review.getId(),
                    TYPE_FEEDBACK,
                    String.valueOf(review.getId()),
                    batch == null ? null : String.valueOf(batch.getClassId()),
                    String.valueOf(review.getStudentId()),
                    String.valueOf(review.getBatchId()),
                    null,
                    batchTitle + " · V" + review.getVersionNo() + " 审核（" + review.getDecision() + "）",
                    summary(commentOf(review), review.getRequiredFix()),
                    TeachingTime.toView(review.getReviewedAt()),
                    detailPath(review.getBatchId(), review.getSubmissionId())));
        }
    }

    private Map<Long, AssignmentBatchEntity> loadBatches(List<Long> classIds, Long batchId) {
        if (batchId != null) {
            AssignmentBatchEntity batch = batchMapper.selectById(batchId);
            if (batch == null) {
                throw ApiException.notFound("BATCH_NOT_FOUND", "未找到该作业批次");
            }
            Map<Long, AssignmentBatchEntity> single = new LinkedHashMap<>();
            single.put(batch.getId(), batch);
            return single;
        }
        var query = Wrappers.lambdaQuery(AssignmentBatchEntity.class);
        if (classIds != null) {
            if (classIds.isEmpty()) {
                return Map.of();
            }
            query.in(AssignmentBatchEntity::getClassId, classIds);
        }
        Map<Long, AssignmentBatchEntity> batches = new LinkedHashMap<>();
        for (AssignmentBatchEntity batch : batchMapper.selectList(query)) {
            batches.put(batch.getId(), batch);
        }
        return batches;
    }

    private static String normalizeType(String typeText) {
        String type = TeachingIds.blankToNull(typeText);
        if (type == null) {
            return null;
        }
        String normalized = type.toUpperCase(Locale.ROOT);
        if (!RECORD_TYPES.contains(normalized)) {
            throw ApiException.badRequest("VALIDATION_ERROR",
                    "type 必须为 TEACHING_RECORD / SUBMISSION_VERSION / FEEDBACK");
        }
        return normalized;
    }

    private static String commentOf(SubmissionReviewEntity review) {
        return review.getComment() == null ? review.getDecision() : review.getComment();
    }

    private static String detailPath(Long batchId, Long submissionId) {
        return "/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId;
    }

    private static LocalDateTime orElse(LocalDateTime value, LocalDateTime fallback) {
        return value == null ? fallback : value;
    }

    private static String summary(String main, String extra) {
        String text = main == null ? "" : main.trim();
        if (extra != null && !extra.isBlank()) {
            text = text.isEmpty() ? extra.trim() : text + "；" + extra.trim();
        }
        if (text.length() <= SUMMARY_MAX) {
            return text;
        }
        return text.substring(0, SUMMARY_MAX) + "…";
    }
}
