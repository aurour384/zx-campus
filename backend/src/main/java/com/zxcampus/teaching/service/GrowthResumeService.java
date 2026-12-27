package com.zxcampus.teaching.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.GrowthResumeView;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.BatchItemEntity;
import com.zxcampus.teaching.entity.CourseStudentProgressEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.entity.SubmissionItemEntity;
import com.zxcampus.teaching.entity.SubmissionReviewEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.BatchItemMapper;
import com.zxcampus.teaching.mapper.CourseStudentProgressMapper;
import com.zxcampus.teaching.mapper.SubmissionItemMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.mapper.SubmissionReviewMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingIds;
import com.zxcampus.teaching.support.TeachingTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

/**
 * 乙05：成长履历聚合只读。
 * 学生只看本人；教师按班级范围、管理员可指定学生查看；
 * 作品来自已提交版本（草稿不落库），老师确认的课程进度单独并列返回。
 */
@Service
public class GrowthResumeService {

    private final SubmissionMapper submissionMapper;
    private final SubmissionItemMapper submissionItemMapper;
    private final SubmissionReviewMapper reviewMapper;
    private final BatchItemMapper batchItemMapper;
    private final AssignmentBatchMapper batchMapper;
    private final CourseStudentProgressMapper progressMapper;
    private final AcademicLookupMapper academicLookup;
    private final TeachingAccess access;

    public GrowthResumeService(
            SubmissionMapper submissionMapper,
            SubmissionItemMapper submissionItemMapper,
            SubmissionReviewMapper reviewMapper,
            BatchItemMapper batchItemMapper,
            AssignmentBatchMapper batchMapper,
            CourseStudentProgressMapper progressMapper,
            AcademicLookupMapper academicLookup,
            TeachingAccess access) {
        this.submissionMapper = submissionMapper;
        this.submissionItemMapper = submissionItemMapper;
        this.reviewMapper = reviewMapper;
        this.batchItemMapper = batchItemMapper;
        this.batchMapper = batchMapper;
        this.progressMapper = progressMapper;
        this.academicLookup = academicLookup;
        this.access = access;
    }

    public GrowthResumeView myResume(PlatformUserPrincipal principal) {
        return resume(principal, null);
    }

    public GrowthResumeView resume(PlatformUserPrincipal principal, String studentIdText) {
        Long studentId;
        if (studentIdText == null || studentIdText.isBlank()) {
            studentId = access.requireStudent(principal).studentId();
        } else {
            studentId = TeachingIds.parse(studentIdText, "studentId");
            if (access.isStudent(principal)) {
                TeachingAccess.StudentIdentity me = access.requireStudent(principal);
                if (!me.studentId().equals(studentId)) {
                    throw TeachingAccess.forbidden("NOT_STUDENT_SELF", "只能查看本人的成长履历");
                }
            } else {
                access.requireTeacherOrAdmin(principal);
                Long classId = academicLookup.findStudentClassId(studentId);
                if (classId == null) {
                    throw ApiException.notFound("STUDENT_NOT_FOUND", "未找到该学生");
                }
                if (!access.isAdmin(principal)) {
                    access.requireClassTeacher(principal, classId);
                }
            }
        }
        Long classId = academicLookup.findStudentClassId(studentId);
        if (classId == null) {
            throw ApiException.notFound("STUDENT_NOT_FOUND", "未找到该学生");
        }
        return new GrowthResumeView(
                String.valueOf(studentId),
                academicLookup.findStudentName(studentId),
                String.valueOf(classId),
                progressOf(studentId),
                worksOf(studentId));
    }

    private List<GrowthResumeView.Progress> progressOf(Long studentId) {
        return progressMapper.selectList(Wrappers.lambdaQuery(CourseStudentProgressEntity.class)
                        .eq(CourseStudentProgressEntity::getStudentId, studentId)
                        .orderByDesc(CourseStudentProgressEntity::getUpdatedAt))
                .stream()
                .map(progress -> new GrowthResumeView.Progress(
                        TeachingIds.str(progress.getCourseVersionId()),
                        progress.getCourseVersionId() == null ? null
                                : academicLookup.findCourseVersionName(progress.getCourseVersionId()),
                        Boolean.TRUE.equals(progress.getLearnedFlag()),
                        TeachingTime.toView(progress.getLearnedAt()),
                        TeachingIds.str(progress.getConfirmedBy()),
                        progress.getConfirmedBy() == null ? null
                                : academicLookup.findTeacherName(progress.getConfirmedBy()),
                        TeachingTime.toView(progress.getUpdatedAt())))
                .toList();
    }

    private List<GrowthResumeView.Work> worksOf(Long studentId) {
        List<SubmissionEntity> submissions = submissionMapper.selectList(
                Wrappers.lambdaQuery(SubmissionEntity.class)
                        .eq(SubmissionEntity::getStudentId, studentId)
                        .orderByDesc(SubmissionEntity::getSubmittedAt)
                        .orderByDesc(SubmissionEntity::getId));
        if (submissions.isEmpty()) {
            return List.of();
        }
        Set<Long> batchIds = new LinkedHashSet<>();
        Set<Long> submissionIds = new LinkedHashSet<>();
        for (SubmissionEntity submission : submissions) {
            batchIds.add(submission.getBatchId());
            submissionIds.add(submission.getId());
        }
        Map<Long, AssignmentBatchEntity> batches = new HashMap<>();
        batchMapper.selectBatchIds(batchIds).forEach(batch -> batches.put(batch.getId(), batch));
        Map<Long, BatchItemEntity> itemMeta = new HashMap<>();
        batchItemMapper.selectList(Wrappers.lambdaQuery(BatchItemEntity.class)
                        .in(BatchItemEntity::getBatchId, batchIds))
                .forEach(item -> itemMeta.put(item.getId(), item));
        Map<Long, List<SubmissionItemEntity>> itemsBySubmission = new HashMap<>();
        submissionItemMapper.selectList(Wrappers.lambdaQuery(SubmissionItemEntity.class)
                        .in(SubmissionItemEntity::getSubmissionId, submissionIds)
                        .orderByAsc(SubmissionItemEntity::getSortNo))
                .forEach(item -> itemsBySubmission
                        .computeIfAbsent(item.getSubmissionId(), key -> new ArrayList<>())
                        .add(item));
        Map<Long, List<SubmissionReviewEntity>> reviewsBySubmission = new HashMap<>();
        reviewMapper.selectList(Wrappers.lambdaQuery(SubmissionReviewEntity.class)
                        .in(SubmissionReviewEntity::getSubmissionId, submissionIds)
                        .orderByAsc(SubmissionReviewEntity::getRoundNo))
                .forEach(review -> reviewsBySubmission
                        .computeIfAbsent(review.getSubmissionId(), key -> new ArrayList<>())
                        .add(review));

        List<GrowthResumeView.Work> works = new ArrayList<>();
        for (SubmissionEntity submission : submissions) {
            AssignmentBatchEntity batch = batches.get(submission.getBatchId());
            List<GrowthResumeView.Item> items = itemsBySubmission
                    .getOrDefault(submission.getId(), List.of()).stream()
                    .map(item -> {
                        BatchItemEntity meta = itemMeta.get(item.getBatchItemId());
                        return new GrowthResumeView.Item(
                                meta == null ? null : meta.getItemCode(),
                                meta == null ? null : meta.getItemName(),
                                item.getItemType(), item.getTextContent(), item.getFileId(),
                                item.getExternalUrl(), Boolean.TRUE.equals(item.getMissingFlag()));
                    })
                    .toList();
            List<GrowthResumeView.Review> reviews = reviewsBySubmission
                    .getOrDefault(submission.getId(), List.of()).stream()
                    .map(review -> new GrowthResumeView.Review(
                            String.valueOf(review.getId()), review.getDecision(), review.getComment(),
                            review.getRequiredFix(), review.getRoundNo() == null ? 1 : review.getRoundNo(),
                            TeachingTime.toView(review.getReviewedAt()),
                            TeachingIds.str(review.getReviewerId()),
                            review.getReviewerId() == null ? null
                                    : academicLookup.findTeacherName(review.getReviewerId()),
                            review.getSupersededById() != null))
                    .toList();
            works.add(new GrowthResumeView.Work(
                    String.valueOf(submission.getId()),
                    String.valueOf(submission.getBatchId()),
                    batch == null ? null : batch.getBatchNo(),
                    batch == null ? null : batch.getTitle(),
                    String.valueOf(submission.getClassId()),
                    batch == null ? null : TeachingIds.str(batch.getCourseVersionId()),
                    batch == null ? null : TeachingIds.str(batch.getSessionId()),
                    batch == null ? null : TeachingIds.str(batch.getTeacherId()),
                    batch == null || batch.getTeacherId() == null ? null
                            : academicLookup.findTeacherName(batch.getTeacherId()),
                    submission.getVersionNo(), submission.getStatus(),
                    TeachingTime.toView(submission.getSubmittedAt()), submission.getSummary(),
                    submission.getRepoUrl(), submission.getBranchUrl(),
                    Boolean.TRUE.equals(submission.getSnapshotSaved()), submission.getSnapshotNote(),
                    items, reviews));
        }
        return works;
    }
}
