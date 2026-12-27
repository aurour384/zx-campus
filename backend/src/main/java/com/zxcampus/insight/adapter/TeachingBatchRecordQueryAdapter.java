package com.zxcampus.insight.adapter;

import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.StudentView;
import com.zxcampus.academic.service.AcademicCourseService;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.ReceiverRecord;
import com.zxcampus.insight.port.ReviewRecord;
import com.zxcampus.insight.port.SubmissionRecord;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.BatchSummaryView;
import com.zxcampus.teaching.dto.BatchView;
import com.zxcampus.teaching.dto.PendingSubmissionView;
import com.zxcampus.teaching.dto.SubmissionView;
import com.zxcampus.teaching.service.AssignmentBatchService;
import com.zxcampus.teaching.service.AssignmentSubmissionService;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 真实批次适配器：复用乙（teaching）公开服务读取批次、接收名单与提交记录，不直连教学域表。
 * 显式设置 zx.insight.batch.source=teaching 时启用（或属性缺失时按 matchIfMissing 兜底），
 * 结果 simulated=false、dataSource=TEACHING；默认的 zx.insight.batch.source=sample（application.yml 默认）
 * 回退 {@link SampleBatchRecordAdapter} 样例数据，保持演示/验收口径与既有文档一致。
 * 范围沿用乙当前班级范围规则：教师只能看到本人负责班级的批次，管理员全量查看。
 * 审核结论（通过/退回、决定时间与意见）复用乙 D3 {@link AssignmentSubmissionService#detail} 的审核历史
 * （{@code versions[].reviews}），每个版本取未被改判覆盖的最新一轮；审核时间参与首次批改平均耗时统计。
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "zx.insight.batch", name = "source", havingValue = "teaching", matchIfMissing = true)
public class TeachingBatchRecordQueryAdapter implements BatchRecordQueryPort {

    private static final String ROLE_TEACHER = "TEACHER";
    private static final String ROLE_ADMIN = "ADMIN";

    private final AssignmentBatchService batchService;
    private final AssignmentSubmissionService submissionService;
    private final AcademicDirectoryService directoryService;
    private final AcademicCourseService courseService;

    public TeachingBatchRecordQueryAdapter(
            AssignmentBatchService batchService,
            AssignmentSubmissionService submissionService,
            AcademicDirectoryService directoryService,
            AcademicCourseService courseService) {
        this.batchService = batchService;
        this.submissionService = submissionService;
        this.directoryService = directoryService;
        this.courseService = courseService;
    }

    @Override
    public List<BatchSummary> listBatches() {
        return listBatches(null);
    }

    @Override
    public List<BatchSummary> listBatches(PlatformUserPrincipal principal) {
        requireTeacherViewer(principal);
        Map<String, ClassView> classById = classViews();
        Map<String, CourseVersionView> courseById = courseViews();
        List<BatchSummaryView> batches = batchService.list(principal, null, null);
        return batches.stream()
                .map(batch -> {
                    ClassView classView = classById.get(batch.classId());
                    return new BatchSummary(
                            batch.batchId(),
                            batch.title(),
                            batch.classId(),
                            classView == null ? batch.classId() : classView.name(),
                            courseName(classView == null ? null : classView.courseVersionId(), courseById),
                            batch.dueAt(),
                            batch.receiverCount(),
                            false);
                })
                .toList();
    }

    @Override
    public Optional<BatchRecord> findBatch(String batchId) {
        return findBatch(null, batchId);
    }

    @Override
    public Optional<BatchRecord> findBatch(PlatformUserPrincipal principal, String batchId) {
        requireTeacherViewer(principal);
        BatchView batch = batchService.detail(principal, batchId);
        Map<String, ClassView> classById = classViews();
        Map<String, CourseVersionView> courseById = courseViews();
        Map<String, StudentView> studentById = studentViews();
        ClassView classView = classById.get(batch.classId());
        String className = classView == null ? batch.classId() : classView.name();
        String courseName = courseName(batch.courseVersionId(), courseById);

        Map<String, List<PendingSubmissionView>> pendingByStudent = new HashMap<>();
        for (PendingSubmissionView submission : submissionService.listForTeacher(principal, batchId, null)) {
            pendingByStudent.computeIfAbsent(submission.studentId(), key -> new ArrayList<>()).add(submission);
        }
        Map<String, List<SubmissionRecord>> submissionsByStudent = new HashMap<>();
        for (Map.Entry<String, List<PendingSubmissionView>> entry : pendingByStudent.entrySet()) {
            Map<Integer, ReviewRecord> reviewsByVersion = loadReviewHistory(principal, batchId, entry.getValue());
            submissionsByStudent.put(entry.getKey(), entry.getValue().stream()
                    .sorted(Comparator.comparingInt(PendingSubmissionView::versionNo))
                    .map(submission -> {
                        ReviewRecord review = reviewsByVersion.get(submission.versionNo());
                        if (review == null) {
                            review = mapReview(submission.status());
                        }
                        return new SubmissionRecord(submission.versionNo(), submission.submittedAt(), review);
                    })
                    .toList());
        }
        List<ReceiverRecord> receivers = batch.receivers() == null ? List.of()
                : batch.receivers().stream()
                        .filter(receiver -> receiver.revokedAt() == null)
                        .map(receiver -> {
                            StudentView student = studentById.get(receiver.studentId());
                            String studentNo = student == null || student.studentNo() == null
                                    ? "" : student.studentNo();
                            return new ReceiverRecord(
                                    receiver.studentId(),
                                    studentNo,
                                    receiver.studentName(),
                                    submissionsByStudent.getOrDefault(receiver.studentId(), List.of()));
                        })
                        .toList();
        return Optional.of(new BatchRecord(
                batch.batchId(), batch.title(), className, courseName, batch.dueAt(), false, receivers));
    }

    /**
     * 读取该生在该批的审核历史：仅对存在 PASSED/RETURNED 提交的学生调用一次乙 detail（返回全部版本与每版审核），
     * 每个版本取未被改判覆盖（supersededByReviewId 为空）的最新一轮，带出决定时间与意见。
     */
    private Map<Integer, ReviewRecord> loadReviewHistory(
            PlatformUserPrincipal principal, String batchId, List<PendingSubmissionView> submissions) {
        Optional<PendingSubmissionView> reviewed = submissions.stream()
                .filter(submission -> "PASSED".equalsIgnoreCase(submission.status())
                        || "RETURNED".equalsIgnoreCase(submission.status()))
                .max(Comparator.comparingInt(PendingSubmissionView::versionNo));
        if (reviewed.isEmpty()) {
            return Map.of();
        }
        SubmissionView detail = submissionService.detail(principal, batchId, reviewed.get().submissionId());
        Map<Integer, ReviewRecord> reviewsByVersion = new HashMap<>();
        if (detail == null || detail.versions() == null) {
            return reviewsByVersion;
        }
        for (SubmissionView.Version version : detail.versions()) {
            if (version.reviews() == null) {
                continue;
            }
            version.reviews().stream()
                    .filter(review -> review.supersededByReviewId() == null)
                    .max(Comparator.comparingInt(SubmissionView.Review::roundNo))
                    .map(review -> toReviewRecord(review.decision(), review.reviewedAt(), review.comment()))
                    .ifPresent(review -> reviewsByVersion.put(version.versionNo(), review));
        }
        return reviewsByVersion;
    }

    /**
     * 兜底映射：审核历史不可用或提交尚未审核时按提交状态映射结果（决定时间与意见留空，不计入首次批改耗时）。
     */
    static ReviewRecord mapReview(String status) {
        return toReviewRecord(status, null, null);
    }

    static ReviewRecord toReviewRecord(String decision, OffsetDateTime decidedAt, String comment) {
        if (decision == null) {
            return null;
        }
        ReviewRecord.ReviewResult result = switch (decision.toUpperCase(Locale.ROOT)) {
            case "PASSED" -> ReviewRecord.ReviewResult.PASSED;
            case "RETURNED" -> ReviewRecord.ReviewResult.RETURNED;
            default -> null;
        };
        return result == null ? null : new ReviewRecord(result, decidedAt, comment);
    }

    private static void requireTeacherViewer(PlatformUserPrincipal principal) {
        boolean allowed = principal != null && (principal.getRoleCodes().contains(ROLE_TEACHER)
                || principal.getRoleCodes().contains(ROLE_ADMIN));
        if (!allowed) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED",
                    "真实批次统计仅支持负责教师或管理员账号");
        }
    }

    private Map<String, ClassView> classViews() {
        Map<String, ClassView> byId = new HashMap<>();
        for (ClassView view : directoryService.listClasses()) {
            byId.put(view.classId(), view);
        }
        return byId;
    }

    private Map<String, CourseVersionView> courseViews() {
        Map<String, CourseVersionView> byId = new HashMap<>();
        for (CourseVersionView view : courseService.listCourseVersions()) {
            byId.put(view.courseVersionId(), view);
        }
        return byId;
    }

    private Map<String, StudentView> studentViews() {
        Map<String, StudentView> byId = new HashMap<>();
        for (StudentView view : directoryService.listStudents()) {
            byId.put(view.studentId(), view);
        }
        return byId;
    }

    private static String courseName(String courseVersionId, Map<String, CourseVersionView> courseById) {
        CourseVersionView view = courseVersionId == null ? null : courseById.get(courseVersionId);
        return view == null ? null : view.name();
    }
}
