package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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
import com.zxcampus.teaching.dto.SubmissionView;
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
        verify(submissionService, never()).detail(any(), any(), any());
    }

    @Test
    void findBatchAttachesReviewHistoryDecidedAtAndCommentAndCountsFirstReviewMinutes() {
        stubAcademicDirectory();
        when(batchService.detail(TEACHER, "6")).thenReturn(batchView());
        OffsetDateTime firstSubmittedAt = OffsetDateTime.of(2026, 12, 24, 15, 0, 0, 0, CST);
        OffsetDateTime secondSubmittedAt = OffsetDateTime.of(2026, 12, 25, 9, 0, 0, 0, CST);
        OffsetDateTime firstReviewedAt = OffsetDateTime.of(2026, 12, 24, 15, 15, 0, 0, CST);
        OffsetDateTime secondReviewedAt = OffsetDateTime.of(2026, 12, 25, 9, 30, 0, 0, CST);
        when(submissionService.listForTeacher(TEACHER, "6", null)).thenReturn(List.of(
                new PendingSubmissionView("4", "3001", "陈思宁", 2, "PASSED", secondSubmittedAt, false),
                new PendingSubmissionView("3", "3001", "陈思宁", 1, "RETURNED", firstSubmittedAt, true)));
        when(submissionService.detail(TEACHER, "6", "4")).thenReturn(new SubmissionView(
                "4", "6", "3001", "陈思宁", "1001", 2, "PASSED", secondSubmittedAt,
                "第二次提交", null, "https://example.com/repo", false, "未留存快照", true, false,
                List.of(),
                List.of(
                        new SubmissionView.Version("3", 1, null, "RETURNED", firstSubmittedAt, List.of(
                                new SubmissionView.Review("11", "RETURNED", "缺少个人分支地址", "补齐分支",
                                        1, firstReviewedAt, "2001", "张豪", null, null))),
                        new SubmissionView.Version("4", 2, "3", "PASSED", secondSubmittedAt, List.of(
                                new SubmissionView.Review("12", "PASSED", "补交通过", null,
                                        1, secondReviewedAt, "2001", "张豪", null, null)))),
                new SubmissionView.Review("12", "PASSED", "补交通过", null,
                        1, secondReviewedAt, "2001", "张豪", null, null)));

        BatchRecord batch = adapter.findBatch(TEACHER, "6").orElseThrow();
        BatchStatService service = new BatchStatService(adapter);
        BatchStatisticsView stats = service.getStatistics(TEACHER, "6");

        ReceiverRecord receiver = batch.receivers().get(0);
        assertThat(receiver.submissions()).hasSize(2);
        assertThat(receiver.submissions().get(0).review().result()).isEqualTo(ReviewRecord.ReviewResult.RETURNED);
        assertThat(receiver.submissions().get(0).review().decidedAt()).isEqualTo(firstReviewedAt);
        assertThat(receiver.submissions().get(0).review().comment()).isEqualTo("缺少个人分支地址");
        assertThat(receiver.submissions().get(1).review().result()).isEqualTo(ReviewRecord.ReviewResult.PASSED);
        assertThat(receiver.submissions().get(1).review().decidedAt()).isEqualTo(secondReviewedAt);
        assertThat(receiver.submissions().get(1).review().comment()).isEqualTo("补交通过");

        assertThat(stats.receivedCount()).isEqualTo(1);
        assertThat(stats.submittedCount()).isEqualTo(1);
        assertThat(stats.submissionCount()).isEqualTo(2);
        assertThat(stats.resubmissionCount()).isEqualTo(1);
        assertThat(stats.passedCount()).isEqualTo(1);
        assertThat(stats.returnedCount()).isZero();
        assertThat(stats.pendingReviewCount()).isZero();
        assertThat(stats.passRate().percent()).isEqualTo(100.0);
        assertThat(stats.firstReview().averageMinutes()).isEqualTo(15);
        assertThat(stats.firstReview().reviewedStudentCount()).isEqualTo(1);
        verify(submissionService, org.mockito.Mockito.atLeastOnce()).detail(TEACHER, "6", "4");
    }

    @Test
    void supersededReviewRoundsUseLatestActiveReviewOnly() {
        stubAcademicDirectory();
        when(batchService.detail(TEACHER, "6")).thenReturn(batchView());
        OffsetDateTime submittedAt = OffsetDateTime.of(2026, 12, 24, 15, 0, 0, 0, CST);
        OffsetDateTime firstRoundAt = OffsetDateTime.of(2026, 12, 24, 15, 10, 0, 0, CST);
        OffsetDateTime secondRoundAt = OffsetDateTime.of(2026, 12, 24, 15, 20, 0, 0, CST);
        when(submissionService.listForTeacher(TEACHER, "6", null)).thenReturn(List.of(
                new PendingSubmissionView("3", "3001", "陈思宁", 1, "PASSED", submittedAt, true)));
        when(submissionService.detail(TEACHER, "6", "3")).thenReturn(new SubmissionView(
                "3", "6", "3001", "陈思宁", "1001", 1, "PASSED", submittedAt,
                "首次提交", null, null, false, "未提交分支地址", true, false,
                List.of(),
                List.of(new SubmissionView.Version("3", 1, null, "PASSED", submittedAt, List.of(
                        new SubmissionView.Review("21", "RETURNED", "误退", "补齐", 1,
                                firstRoundAt, "2001", "张豪", "22", secondRoundAt),
                        new SubmissionView.Review("22", "PASSED", "改判通过", null, 2,
                                secondRoundAt, "2001", "张豪", null, null)))),
                new SubmissionView.Review("22", "PASSED", "改判通过", null, 2,
                        secondRoundAt, "2001", "张豪", null, null)));

        BatchRecord batch = adapter.findBatch(TEACHER, "6").orElseThrow();
        ReviewRecord review = batch.receivers().get(0).submissions().get(0).review();

        assertThat(review.result()).isEqualTo(ReviewRecord.ReviewResult.PASSED);
        assertThat(review.decidedAt()).isEqualTo(secondRoundAt);
        assertThat(review.comment()).isEqualTo("改判通过");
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
    void studentAndAnonymousViewerAreRejectedInRealMode() {
        assertForbidden(() -> adapter.listBatches(STUDENT));
        assertForbidden(() -> adapter.listBatches(null));
        assertForbidden(() -> adapter.listBatches());
        assertForbidden(() -> adapter.findBatch(STUDENT, "6"));
        verifyNoInteractions(batchService, submissionService, directoryService, courseService);
    }

    @Test
    void adminViewerReadsFullBatchesInRealMode() {
        stubAcademicDirectory();
        when(batchService.list(eq(ADMIN), isNull(), isNull())).thenReturn(List.of(batchSummary()));

        List<BatchSummary> batches = adapter.listBatches(ADMIN);

        assertThat(batches).hasSize(1);
        assertThat(batches.get(0).batchId()).isEqualTo("6");
        assertThat(batches.get(0).className()).isEqualTo("知行1班");
        assertThat(batches.get(0).simulated()).isFalse();
        verify(batchService).list(eq(ADMIN), isNull(), isNull());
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

    private static void assertForbidden(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        assertThatThrownBy(callable)
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(api.getCode()).isEqualTo("ROLE_NOT_ALLOWED");
                });
    }

    private static BatchSummaryView batchSummary() {
        return new BatchSummaryView(
                "6", "AB-20261224-006", "1001", "D2 联调批次", "WHOLE_CLASS", "PUBLISHED",
                DUE, DUE, 1, 0);
    }

    private void stubAcademicDirectory() {        when(directoryService.listClasses()).thenReturn(List.of(
                new ClassView("1001", "C1001", "知行1班", "2001", "4001", "ACTIVE")));
        when(courseService.listCourseVersions()).thenReturn(List.of(
                new CourseVersionView("4001", "V20261224-JOINT", "Web 全栈实战", "PUBLISHED", null)));
        when(directoryService.listStudents()).thenReturn(List.of(
                new StudentView("3001", "S3001", "陈思宁", "软件", null, null, "3001", "1001", "ACTIVE", false),
                new StudentView("3002", "S3002", "周子墨", "软件", null, null, "3002", "1002", "ACTIVE", false)));
    }

    private static BatchView batchView() {
        return new BatchView(
                "6", "AB-20261224-006", "1001", "4001", "5003", "2001",
                "D2 联调批次", "任务说明", null, null, null, null,
                "WHOLE_CLASS", 1, "PUBLISHED", DUE, DUE, 1,
                List.of(new BatchView.Item("67", "TEXT", "提交说明", "TEXT", true, 0, null)),
                List.of(
                        new BatchView.Receiver("3001", "陈思宁", "1001", DUE, null),
                        new BatchView.Receiver("3002", "周子墨", "1002", DUE, DUE)));
    }
}
