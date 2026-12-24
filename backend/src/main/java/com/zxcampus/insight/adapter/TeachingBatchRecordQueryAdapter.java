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
import com.zxcampus.teaching.service.AssignmentBatchService;
import com.zxcampus.teaching.service.AssignmentSubmissionService;
import java.util.ArrayList;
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
 * 仅在 zx.insight.batch.source=teaching 时启用，结果 simulated=false、dataSource=TEACHING；
 * 默认（sample）仍由 {@link SampleBatchRecordAdapter} 提供样例数据。
 * 范围沿用乙当前负责教师（班主任）规则：教师只能看到本人负责班级的批次；
 * 管理员全量查看待乙/丁接口开放；审核结论（通过/退回的时间与意见）待乙 D3 审核接口，
 * 当前按提交状态映射结果、决定时间留空（不参与首次批改耗时统计）。
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "zx.insight.batch", name = "source", havingValue = "teaching")
public class TeachingBatchRecordQueryAdapter implements BatchRecordQueryPort {

    private static final String ROLE_TEACHER = "TEACHER";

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

        Map<String, List<SubmissionRecord>> submissionsByStudent = new HashMap<>();
        for (PendingSubmissionView submission : submissionService.listForTeacher(principal, batchId, null)) {
            submissionsByStudent.computeIfAbsent(submission.studentId(), key -> new ArrayList<>())
                    .add(new SubmissionRecord(
                            submission.versionNo(), submission.submittedAt(), mapReview(submission.status())));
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
     * 乙当前只实现首次提交（状态 SUBMITTED）；PASSED/RETURNED 的审核时间与意见待乙 D3 审核接口。
     * 决定时间缺失时不计入首次批改平均耗时，待接口到位后补上 decidedAt 与 comment。
     */
    static ReviewRecord mapReview(String status) {
        if (status == null) {
            return null;
        }
        return switch (status.toUpperCase(Locale.ROOT)) {
            case "PASSED" -> new ReviewRecord(ReviewRecord.ReviewResult.PASSED, null, null);
            case "RETURNED" -> new ReviewRecord(ReviewRecord.ReviewResult.RETURNED, null, null);
            default -> null;
        };
    }

    private static void requireTeacherViewer(PlatformUserPrincipal principal) {
        if (principal == null || !principal.getRoleCodes().contains(ROLE_TEACHER)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED",
                    "真实批次统计当前仅支持负责教师账号（管理员全量查看与审核结论待教学域接口开放）");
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
