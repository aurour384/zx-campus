package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.StudentView;
import com.zxcampus.academic.service.AcademicCourseService;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.BatchStatisticsView;
import com.zxcampus.insight.dto.StudentStatus;
import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.ReceiverRecord;
import com.zxcampus.insight.port.ReviewRecord;
import com.zxcampus.insight.service.BatchStatService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.BatchSummaryView;
import com.zxcampus.teaching.dto.BatchView;
import com.zxcampus.teaching.dto.PendingSubmissionView;
import com.zxcampus.teaching.service.AssignmentBatchService;
import com.zxcampus.teaching.service.AssignmentSubmissionService;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class TeachingBatchRecordQueryAdapterTest {

    private static final ZoneOffset CST = ZoneOffset.ofHours(8);
    private static final PlatformUserPrincipal TEACHER =
            new PlatformUserPrincipal(2001L, "teacher", "", "张豪", "ACTIVE", List.of("TEACHER"));
    private static final PlatformUserPrincipal ADMIN =
            new PlatformUserPrincipal(1L, "admin", "", "平台管理员", "ACTIVE", List.of("ADMIN"));
    private static final PlatformUserPrincipal STUDENT =
            new PlatformUserPrincipal(3001L, "student", "", "陈思宁", "ACTIVE", List.of("STUDENT"));
    private static final OffsetDateTime DUE = OffsetDateTime.of(2026, 12, 31, 18, 0, 0, 0, CST);

    private final AssignmentBatchService batchService = mock(AssignmentBatchService.class);
    private final AssignmentSubmissionService submissionService = mock(AssignmentSubmissionService.class);
    private final AcademicDirectoryService directoryService = mock(AcademicDirectoryService.class);
    private final AcademicCourseService courseService = mock(AcademicCourseService.class);
    private final TeachingBatchRecordQueryAdapter adapter = new TeachingBatchRecordQueryAdapter(
            batchService, submissionService, directoryService, courseService);

    @Test
    void listBatchesMapsRealTeachingBatchWithClassNameAndCourseName() {
        stubAcademicDirectory();
        when(batchService.list(TEACHER, null, null)).thenReturn(List.of(new BatchSummaryView(
                "6", "AB-20261224-006", "1001", "D2 联调批次", "WHOLE_CLASS", "PUBLISHED",
                DUE, DUE, 1, 0)));

        List<BatchSummary> batches = adapter.listBatches(TEACHER);
        BatchStatService service = new BatchStatService(adapter);

        assertThat(batches).hasSize(1);
        BatchSummary summary = batches.get(0);
        assertThat(summary.batchId()).isEqualTo("6");
        assertThat(summary.batchName()).isEqualTo("D2 联调批次");
        assertThat(summary.className()).isEqualTo("知行1班");
        assertThat(summary.courseName()).isEqualTo("Web 全栈实战");
        assertThat(summary.deadline()).isEqualTo(DUE);
        assertThat(summary.receiverCount()).isEqualTo(1);
        assertThat(summary.simulated()).isFalse();
        assertThat(service.listBatches(TEACHER).get(0).dataSource()).isEqualTo("TEACHING");
        assertThat(service.listBatches(TEACHER).get(0).simulated()).isFalse();
    }

    @Test
    void findBatchMapsReceiversAndSubmissionsFromTeachingServices() {
        stubAcademicDirectory();
        when(batchService.detail(TEACHER, "6")).thenReturn(batchView());
        OffsetDateTime submittedAt = OffsetDateTime.of(2026, 12, 24, 15, 0, 0, 0, CST);
        when(submissionService.listForTeacher(TEACHER, "6", null)).thenReturn(List.of(
                new PendingSubmissionView("3", "3001", "陈思宁", 1, "SUBMITTED", submittedAt, true)));

        BatchRecord batch = adapter.findBatch(TEACHER, "6").orElseThrow();
        BatchStatService service = new BatchStatService(adapter);
        BatchStatisticsView stats = service.getStatistics(TEACHER, "6");

        assertThat(batch.simulated()).isFalse();
        assertThat(batch.batchName()).isEqualTo("D2 联调批次");
        assertThat(batch.className()).isEqualTo("知行1班");
        assertThat(batch.courseName()).isEqualTo("Web 全栈实战");
        assertThat(batch.receivers()).hasSize(1);
        ReceiverRecord receiver = batch.receivers().get(0);
        assertThat(receiver.studentId()).isEqualTo("3001");
        assertThat(receiver.studentNo()).isEqualTo("S3001");
        assertThat(receiver.studentName()).isEqualTo("陈思宁");
        assertThat(receiver.submissions()).hasSize(1);
        assertThat(receiver.submissions().get(0).versionNo()).isEqualTo(1);
        assertThat(receiver.submissions().get(0).submittedAt()).isEqualTo(submittedAt);
        assertThat(receiver.submissions().get(0).review()).isNull();

        assertThat(stats.simulated()).isFalse();
        assertThat(stats.dataSource()).isEqualTo("TEACHING");
        assertThat(stats.receivedCount()).isEqualTo(1);
        assertThat(stats.submittedCount()).isEqualTo(1);
        assertThat(stats.submissionCount()).isEqualTo(1);
        assertThat(stats.pendingReviewCount()).isEqualTo(1);
        assertThat(stats.submitRate().percent()).isEqualTo(100.0);
        assertThat(stats.firstReview().averageMinutes()).isNull();
    }

    @Test
    void mapsReviewedStatusesWithoutDecisionTimeUntilTeachingReviewApiExists() {
        assertThat(TeachingBatchRecordQueryAdapter.mapReview("SUBMITTED")).isNull();
        assertThat(TeachingBatchRecordQueryAdapter.mapReview(null)).isNull();
        ReviewRecord passed = TeachingBatchRecordQueryAdapter.mapReview("PASSED");
        assertThat(passed.result()).isEqualTo(ReviewRecord.ReviewResult.PASSED);
        assertThat(passed.decidedAt()).isNull();
        ReviewRecord returned = TeachingBatchRecordQueryAdapter.mapReview("returned");
        assertThat(returned.result()).isEqualTo(ReviewRecord.ReviewResult.RETURNED);
        assertThat(returned.decidedAt()).isNull();
    }

    @Test
    void adminStudentAndAnonymousViewerAreRejectedInRealMode() {
        assertForbidden(() -> adapter.listBatches(ADMIN));
        assertForbidden(() -> adapter.listBatches(STUDENT));
        assertForbidden(() -> adapter.listBatches(null));
        assertForbidden(() -> adapter.listBatches());
        assertForbidden(() -> adapter.findBatch(ADMIN, "6"));
        assertForbidden(() -> adapter.findBatch(STUDENT, "6"));
        verifyNoInteractions(batchService, submissionService, directoryService, courseService);
    }

    @Test
    void statusFilterUsesRealReceiverStatus() {
        stubAcademicDirectory();
        when(batchService.detail(TEACHER, "6")).thenReturn(batchView());
        OffsetDateTime submittedAt = OffsetDateTime.of(2026, 12, 24, 15, 0, 0, 0, CST);
        when(submissionService.listForTeacher(TEACHER, "6", null)).thenReturn(List.of(
                new PendingSubmissionView("3", "3001", "陈思宁", 1, "SUBMITTED", submittedAt, true)));
        BatchStatService service = new BatchStatService(adapter);

        var pending = service.listStudents(TEACHER, "6", StudentStatus.PENDING_REVIEW, null, 1, 10);
        var passed = service.listStudents(TEACHER, "6", StudentStatus.PASSED, null, 1, 10);

        assertThat(pending.total()).isEqualTo(1);
        assertThat(pending.items().get(0).studentNo()).isEqualTo("S3001");
        assertThat(passed.total()).isZero();
    }

    @Test
    void listAndDetailResolveCourseNameFromSameAcademicClassSource() {
        stubAcademicDirectory();
        when(courseService.listCourseVersions()).thenReturn(List.of(
                new CourseVersionView("4001", "V20261224-JOINT", "Web 全栈实战", "PUBLISHED", null),
                new CourseVersionView("4002", "V20261225-OLD", "旧版课程名", "PUBLISHED", null)));
        when(batchService.list(TEACHER, null, null)).thenReturn(List.of(new BatchSummaryView(
                "6", "AB-20261224-006", "1001", "D2 联调批次", "WHOLE_CLASS", "PUBLISHED",
                DUE, DUE, 1, 0)));
        // 乙批次上残留旧 courseVersionId(4002)，甲班级当前版本为 4001：列表与详情都应以班级视图为准
        when(batchService.detail(TEACHER, "6")).thenReturn(batchView("4002"));
        when(submissionService.listForTeacher(TEACHER, "6", null)).thenReturn(List.of());

        String listCourseName = adapter.listBatches(TEACHER).get(0).courseName();
        String detailCourseName = adapter.findBatch(TEACHER, "6").orElseThrow().courseName();

        assertThat(listCourseName).isEqualTo("Web 全栈实战");
        assertThat(detailCourseName).isEqualTo(listCourseName);
    }

    @Test
    void detailFallsBackToBatchCourseWhenClassViewMissing() {
        stubAcademicDirectory();
        when(batchService.detail(TEACHER, "6")).thenReturn(new BatchView(
                "6", "AB-20261224-006", "9999", "4001", "5003", "2001",
                "D2 联调批次", "任务说明", null, null, null, null,
                "WHOLE_CLASS", 0, "PUBLISHED", DUE, DUE, 1, List.of(), List.of()));
        when(submissionService.listForTeacher(TEACHER, "6", null)).thenReturn(List.of());

        BatchRecord batch = adapter.findBatch(TEACHER, "6").orElseThrow();

        assertThat(batch.className()).isEqualTo("9999");
        assertThat(batch.courseName()).isEqualTo("Web 全栈实战");
    }

    private static void assertForbidden(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        assertThatThrownBy(callable)
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(api.getCode()).isEqualTo("ROLE_NOT_ALLOWED");
                });
    }

    private void stubAcademicDirectory() {
        when(directoryService.listClasses()).thenReturn(List.of(
                new ClassView("1001", "C1001", "知行1班", "2001", "4001", "ACTIVE")));
        when(courseService.listCourseVersions()).thenReturn(List.of(
                new CourseVersionView("4001", "V20261224-JOINT", "Web 全栈实战", "PUBLISHED", null)));
        when(directoryService.listStudents()).thenReturn(List.of(
                new StudentView("3001", "S3001", "陈思宁", "软件", null, null, "3001", "1001", "ACTIVE", false),
                new StudentView("3002", "S3002", "周子墨", "软件", null, null, "3002", "1002", "ACTIVE", false)));
    }

    private static BatchView batchView() {
        return batchView("4001");
    }

    private static BatchView batchView(String courseVersionId) {
        return new BatchView(
                "6", "AB-20261224-006", "1001", courseVersionId, "5003", "2001",
                "D2 联调批次", "任务说明", null, null, null, null,
                "WHOLE_CLASS", 1, "PUBLISHED", DUE, DUE, 1,
                List.of(new BatchView.Item("67", "TEXT", "提交说明", "TEXT", true, 0, null)),
                List.of(
                        new BatchView.Receiver("3001", "陈思宁", "1001", DUE, null),
                        new BatchView.Receiver("3002", "周子墨", "1002", DUE, DUE)));
    }
}
