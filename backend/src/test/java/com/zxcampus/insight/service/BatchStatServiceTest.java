package com.zxcampus.insight.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.adapter.SampleBatchRecordAdapter;
import com.zxcampus.insight.dto.BatchStatisticsView;
import com.zxcampus.insight.dto.StudentDetailView;
import com.zxcampus.insight.dto.StudentPageView;
import com.zxcampus.insight.dto.StudentRowView;
import com.zxcampus.insight.dto.StudentStatus;
import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.ReceiverRecord;
import com.zxcampus.insight.port.ReviewRecord;
import com.zxcampus.insight.port.ReviewRecord.ReviewResult;
import com.zxcampus.insight.port.SubmissionRecord;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class BatchStatServiceTest {

    private static final ZoneOffset CST = ZoneOffset.ofHours(8);
    private static final PlatformUserPrincipal VIEWER =
            new PlatformUserPrincipal(2001L, "teacher", "", "张豪", "ACTIVE", List.of("TEACHER"));

    private final BatchStatService sampleService = new BatchStatService(new SampleBatchRecordAdapter());

    @Test
    void sampleBatchMatchesRequirementExample() {
        BatchStatisticsView stats = sampleService.getStatistics(VIEWER,SampleBatchRecordAdapter.SAMPLE_BATCH_ID);

        assertThat(stats.receivedCount()).isEqualTo(20);
        assertThat(stats.submissionCount()).isEqualTo(18);
        assertThat(stats.submittedCount()).isEqualTo(16);
        assertThat(stats.resubmissionCount()).isEqualTo(2);
        assertThat(stats.passedCount()).isEqualTo(12);
        assertThat(stats.pendingSubmitCount()).isEqualTo(4);
        assertThat(stats.pendingReviewCount()).isEqualTo(3);
        assertThat(stats.returnedCount()).isEqualTo(1);
        assertThat(stats.submitRate().percent()).isEqualTo(80.0);
        assertThat(stats.passRate().percent()).isEqualTo(60.0);
        assertThat(stats.submitRate().numerator()).isEqualTo(16);
        assertThat(stats.submitRate().denominator()).isEqualTo(20);
        assertThat(stats.passRate().numerator()).isEqualTo(12);
        assertThat(stats.passRate().denominator()).isEqualTo(20);
        assertThat(stats.firstReview().reviewedStudentCount()).isEqualTo(14);
        assertThat(stats.firstReview().pendingReviewCount()).isEqualTo(3);
        assertThat(stats.firstReview().averageMinutes()).isEqualTo(432);
        assertThat(stats.simulated()).isTrue();
        assertThat(stats.dataSource()).isEqualTo("SAMPLE");
    }

    @Test
    void zeroReceiversShowsNoDataInsteadOfZeroPercent() {
        BatchStatisticsView stats = sampleService.getStatistics(VIEWER,SampleBatchRecordAdapter.EMPTY_BATCH_ID);

        assertThat(stats.receivedCount()).isZero();
        assertThat(stats.submissionCount()).isZero();
        assertThat(stats.submittedCount()).isZero();
        assertThat(stats.submitRate().percent()).isNull();
        assertThat(stats.passRate().percent()).isNull();
        assertThat(stats.firstReview().averageMinutes()).isNull();
    }

    @Test
    void resubmissionCountsAsSubmissionNotAsNewPerson() {
        BatchRecordQueryPort port = singleBatchPort(List.of(
                receiver("s1", "20260001", "甲同学",
                        reviewed(1, at(23, 10, 0), ReviewResult.RETURNED, at(23, 11, 0), "补"),
                        reviewed(2, at(23, 12, 0), ReviewResult.RETURNED, at(23, 13, 0), "补"),
                        reviewed(3, at(23, 14, 0), ReviewResult.PASSED, at(23, 15, 0), null))));
        BatchStatService service = new BatchStatService(port);

        BatchStatisticsView stats = service.getStatistics(VIEWER, "b1");

        assertThat(stats.receivedCount()).isEqualTo(1);
        assertThat(stats.submittedCount()).isEqualTo(1);
        assertThat(stats.submissionCount()).isEqualTo(3);
        assertThat(stats.resubmissionCount()).isEqualTo(2);
        assertThat(stats.passedCount()).isEqualTo(1);
        assertThat(stats.submitRate().percent()).isEqualTo(100.0);
        assertThat(stats.passRate().percent()).isEqualTo(100.0);
    }

    @Test
    void firstReviewUsesFirstSubmissionToFirstDecisionAndSkipsPending() {
        BatchRecordQueryPort port = singleBatchPort(List.of(
                // 10:00 首版提交，11:00 首次决定 → 60 分钟
                receiver("s1", "20260001", "甲同学",
                        reviewed(1, at(23, 10, 0), ReviewResult.RETURNED, at(23, 11, 0), "补"),
                        reviewed(2, at(24, 10, 0), ReviewResult.PASSED, at(24, 16, 0), null)),
                // 9:00 首版提交，12:00 首次决定 → 180 分钟
                receiver("s2", "20260002", "乙同学",
                        reviewed(1, at(23, 9, 0), ReviewResult.PASSED, at(23, 12, 0), null)),
                // 未审核的不计入平均，单独列为待审核
                receiver("s3", "20260003", "丙同学", submitted(1, at(23, 9, 30)))));
        BatchStatService service = new BatchStatService(port);

        BatchStatisticsView stats = service.getStatistics(VIEWER, "b1");

        assertThat(stats.firstReview().averageMinutes()).isEqualTo(120);
        assertThat(stats.firstReview().reviewedStudentCount()).isEqualTo(2);
        assertThat(stats.firstReview().pendingReviewCount()).isEqualTo(1);
        assertThat(stats.pendingReviewCount()).isEqualTo(1);
    }

    @Test
    void unknownBatchReturnsNotFound() {
        assertThatThrownBy(() -> sampleService.getStatistics(VIEWER,"no-such-batch"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(api.getCode()).isEqualTo("BATCH_NOT_FOUND");
                });
    }

    @Test
    void listStudentsFiltersByStatusWithoutChangingStatistics() {
        StudentPageView pendingReview = sampleService.listStudents(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, StudentStatus.PENDING_REVIEW, null, 1, 10);

        assertThat(pendingReview.total()).isEqualTo(3);
        assertThat(pendingReview.items())
                .extracting(StudentRowView::studentName)
                .containsExactly("许一鸣", "邓欣怡", "罗天宇");
        assertThat(pendingReview.items().get(0).latestVersionNo()).isEqualTo(2);
        assertThat(pendingReview.items().get(0).submissionCount()).isEqualTo(2);

        // 筛选只改名单，统计仍按整批接收人计算
        BatchStatisticsView stats = sampleService.getStatistics(VIEWER,SampleBatchRecordAdapter.SAMPLE_BATCH_ID);
        assertThat(stats.receivedCount()).isEqualTo(20);
        assertThat(stats.submitRate().percent()).isEqualTo(80.0);
    }

    @Test
    void listStudentsSupportsKeywordSearchAndPagination() {
        StudentPageView byName = sampleService.listStudents(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, null, "陈思宁", 1, 10);
        assertThat(byName.total()).isEqualTo(1);
        assertThat(byName.items().get(0).studentNo()).isEqualTo("S3101");
        assertThat(byName.items().get(0).status()).isEqualTo(StudentStatus.PASSED);

        StudentPageView byNo = sampleService.listStudents(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, null, " S3120 ", 1, 10);
        assertThat(byNo.total()).isEqualTo(1);
        assertThat(byNo.items().get(0).studentName()).isEqualTo("严若溪");
        assertThat(byNo.items().get(0).status()).isEqualTo(StudentStatus.PENDING_SUBMIT);

        StudentPageView page2 = sampleService.listStudents(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, StudentStatus.PASSED, null, 2, 5);
        assertThat(page2.total()).isEqualTo(12);
        assertThat(page2.items()).hasSize(5);
        assertThat(page2.items().get(0).studentNo()).isEqualTo("S3106");
    }

    @Test
    void listStudentsRejectsInvalidPaging() {
        assertThatThrownBy(() -> sampleService.listStudents(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, null, null, 0, 10))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("page");
        assertThatThrownBy(() -> sampleService.listStudents(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, null, null, 1, 101))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("pageSize");
    }

    @Test
    void studentDetailListsVersionsInOrderWithReview() {
        StudentDetailView detail = sampleService.getStudentDetail(VIEWER,SampleBatchRecordAdapter.SAMPLE_BATCH_ID, "3101");

        assertThat(detail.studentName()).isEqualTo("陈思宁");
        assertThat(detail.status()).isEqualTo(StudentStatus.PASSED);
        assertThat(detail.submissionCount()).isEqualTo(2);
        assertThat(detail.versions()).hasSize(2);
        assertThat(detail.versions().get(0).versionNo()).isEqualTo(1);
        assertThat(detail.versions().get(0).review().result()).isEqualTo("RETURNED");
        assertThat(detail.versions().get(0).review().comment()).contains("分支");
        assertThat(detail.versions().get(1).versionNo()).isEqualTo(2);
        assertThat(detail.versions().get(1).review().result()).isEqualTo("PASSED");

        StudentDetailView resubmitted = sampleService.getStudentDetail(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, "3113");
        assertThat(resubmitted.status()).isEqualTo(StudentStatus.PENDING_REVIEW);
        assertThat(resubmitted.versions().get(1).review()).isNull();
    }

    @Test
    void studentDetailRejectsNonReceiver() {
        assertThatThrownBy(() -> sampleService.getStudentDetail(VIEWER,
                SampleBatchRecordAdapter.SAMPLE_BATCH_ID, "3199"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(api.getCode()).isEqualTo("STUDENT_NOT_FOUND");
                });
    }

    @Test
    void latestVersionDecidesStatus() {
        ReceiverRecord returnedAfterPass = receiver("s1", "20260001", "甲同学",
                reviewed(1, at(23, 10, 0), ReviewResult.PASSED, at(23, 11, 0), null),
                reviewed(2, at(23, 12, 0), ReviewResult.RETURNED, at(23, 13, 0), "新版本还需补充"));
        ReceiverRecord resubmittedAfterPending = receiver("s2", "20260002", "乙同学",
                submitted(1, at(23, 10, 0)));

        assertThat(BatchStatService.resolveStatus(returnedAfterPass)).isEqualTo(StudentStatus.RETURNED);
        assertThat(BatchStatService.resolveStatus(resubmittedAfterPending)).isEqualTo(StudentStatus.PENDING_REVIEW);
    }

    private static BatchRecordQueryPort singleBatchPort(List<ReceiverRecord> receivers) {
        BatchRecord batch = new BatchRecord(
                "b1", "测试批次", "01 班", "测试课程",
                OffsetDateTime.of(2026, 12, 26, 18, 0, 0, 0, CST), false, receivers);
        return new BatchRecordQueryPort() {
            @Override
            public List<BatchSummary> listBatches() {
                return List.of(new BatchSummary(batch.batchId(), batch.batchName(), null, batch.className(),
                        batch.courseName(), batch.deadline(), batch.receivers().size(), false));
            }

            @Override
            public Optional<BatchRecord> findBatch(String batchId) {
                return "b1".equals(batchId) ? Optional.of(batch) : Optional.empty();
            }
        };
    }

    private static OffsetDateTime at(int day, int hour, int minute) {
        return OffsetDateTime.of(2026, 12, day, hour, minute, 0, 0, CST);
    }

    private static ReceiverRecord receiver(String studentId, String studentNo, String studentName,
            SubmissionRecord... submissions) {
        return new ReceiverRecord(studentId, studentNo, studentName, List.of(submissions));
    }

    private static SubmissionRecord submitted(int versionNo, OffsetDateTime submittedAt) {
        return new SubmissionRecord(versionNo, submittedAt, null);
    }

    private static SubmissionRecord reviewed(int versionNo, OffsetDateTime submittedAt,
            ReviewResult result, OffsetDateTime decidedAt, String comment) {
        return new SubmissionRecord(versionNo, submittedAt, new ReviewRecord(result, decidedAt, comment));
    }
}
