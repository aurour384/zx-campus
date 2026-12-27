package com.zxcampus.insight.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.BatchStatisticsView;
import com.zxcampus.insight.dto.BatchSummaryView;
import com.zxcampus.insight.dto.FirstReviewView;
import com.zxcampus.insight.dto.RateView;
import com.zxcampus.insight.dto.ReviewView;
import com.zxcampus.insight.dto.StudentDetailView;
import com.zxcampus.insight.dto.StudentPageView;
import com.zxcampus.insight.dto.StudentRowView;
import com.zxcampus.insight.dto.StudentStatus;
import com.zxcampus.insight.dto.SubmissionVersionView;
import com.zxcampus.insight.port.BatchRecord;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.insight.port.BatchSummary;
import com.zxcampus.insight.port.ReceiverRecord;
import com.zxcampus.insight.port.ReviewRecord;
import com.zxcampus.insight.port.SubmissionRecord;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class BatchStatService {

    private static final String DATA_SOURCE_REAL = "TEACHING";
    private static final String DATA_SOURCE_SAMPLE = "SAMPLE";

    private final BatchRecordQueryPort queryPort;

    public BatchStatService(BatchRecordQueryPort queryPort) {
        this.queryPort = queryPort;
    }

    public List<BatchSummaryView> listBatches(PlatformUserPrincipal principal) {
        return queryPort.listBatches(principal).stream()
                .map(this::toSummary)
                .toList();
    }

    public BatchStatisticsView getStatistics(PlatformUserPrincipal principal, String batchId) {
        BatchRecord batch = requireBatch(principal, batchId);
        List<ReceiverRecord> receivers = batch.receivers();
        int receivedCount = receivers.size();

        int submissionCount = 0;
        int submittedCount = 0;
        int passedCount = 0;
        int pendingReviewCount = 0;
        int returnedCount = 0;
        long firstReviewMinutesSum = 0;
        int reviewedStudentCount = 0;

        for (ReceiverRecord receiver : receivers) {
            int submissions = receiver.submissions().size();
            submissionCount += submissions;
            if (submissions > 0) {
                submittedCount++;
            }
            StudentStatus status = resolveStatus(receiver);
            switch (status) {
                case PASSED -> passedCount++;
                case PENDING_REVIEW -> pendingReviewCount++;
                case RETURNED -> returnedCount++;
                case PENDING_SUBMIT -> {
                }
            }
            OffsetDateTime firstReviewAt = firstReviewDecidedAt(receiver);
            if (firstReviewAt != null) {
                OffsetDateTime firstSubmittedAt = firstSubmittedAt(receiver);
                if (firstSubmittedAt != null) {
                    firstReviewMinutesSum += Math.max(0, Duration.between(firstSubmittedAt, firstReviewAt).toMinutes());
                    reviewedStudentCount++;
                }
            }
        }

        int pendingSubmitCount = receivedCount - submittedCount;
        int resubmissionCount = submissionCount - submittedCount;

        Integer averageMinutes = reviewedStudentCount == 0
                ? null
                : (int) Math.round((double) firstReviewMinutesSum / reviewedStudentCount);

        return new BatchStatisticsView(
                batch.batchId(),
                batch.batchName(),
                batch.className(),
                batch.courseName(),
                batch.deadline(),
                batch.simulated(),
                dataSource(batch.simulated()),
                receivedCount,
                submissionCount,
                submittedCount,
                resubmissionCount,
                passedCount,
                pendingSubmitCount,
                pendingReviewCount,
                returnedCount,
                rate(submittedCount, receivedCount),
                rate(passedCount, receivedCount),
                new FirstReviewView(averageMinutes, reviewedStudentCount, pendingReviewCount)
        );
    }

    public StudentPageView listStudents(PlatformUserPrincipal principal, String batchId,
                                        StudentStatus status, String keyword, int page, int pageSize) {
        if (page < 1) {
            throw ApiException.badRequest("VALIDATION_ERROR", "page 必须大于等于 1");
        }
        if (pageSize < 1 || pageSize > 100) {
            throw ApiException.badRequest("VALIDATION_ERROR", "pageSize 必须在 1 到 100 之间");
        }
        BatchRecord batch = requireBatch(principal, batchId);
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);

        List<StudentRowView> filtered = batch.receivers().stream()
                .map(this::toRow)
                .filter(row -> status == null || row.status() == status)
                .filter(row -> normalizedKeyword.isEmpty()
                        || row.studentName().toLowerCase(Locale.ROOT).contains(normalizedKeyword)
                        || row.studentNo().toLowerCase(Locale.ROOT).contains(normalizedKeyword))
                .sorted(Comparator.comparing(StudentRowView::studentNo))
                .toList();

        int total = filtered.size();
        int fromIndex = Math.min((page - 1) * pageSize, total);
        int toIndex = Math.min(fromIndex + pageSize, total);
        return new StudentPageView(total, page, pageSize, filtered.subList(fromIndex, toIndex));
    }

    public StudentDetailView getStudentDetail(PlatformUserPrincipal principal, String batchId, String studentId) {
        BatchRecord batch = requireBatch(principal, batchId);
        ReceiverRecord receiver = batch.receivers().stream()
                .filter(r -> r.studentId().equals(studentId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("STUDENT_NOT_FOUND", "该学生不在此作业批次的接收名单中"));
        List<SubmissionVersionView> versions = receiver.submissions().stream()
                .sorted(Comparator.comparingInt(SubmissionRecord::versionNo))
                .map(s -> new SubmissionVersionView(
                        s.versionNo(),
                        s.submittedAt(),
                        s.review() == null ? null : new ReviewView(
                                s.review().result().name(),
                                s.review().decidedAt(),
                                s.review().comment())))
                .toList();
        return new StudentDetailView(
                receiver.studentId(),
                receiver.studentNo(),
                receiver.studentName(),
                resolveStatus(receiver),
                versions.size(),
                firstSubmittedAt(receiver),
                firstReviewDecidedAt(receiver),
                versions
        );
    }

    private BatchRecord requireBatch(PlatformUserPrincipal principal, String batchId) {
        return queryPort.findBatch(principal, batchId)
                .orElseThrow(() -> ApiException.notFound("BATCH_NOT_FOUND", "未找到该作业批次"));
    }

    private BatchSummaryView toSummary(BatchSummary summary) {
        return new BatchSummaryView(
                summary.batchId(),
                summary.batchName(),
                summary.className(),
                summary.courseName(),
                summary.deadline(),
                summary.receiverCount(),
                summary.simulated(),
                dataSource(summary.simulated())
        );
    }

    private StudentRowView toRow(ReceiverRecord receiver) {
        List<SubmissionRecord> submissions = receiver.submissions();
        OffsetDateTime lastSubmittedAt = submissions.stream()
                .map(SubmissionRecord::submittedAt)
                .filter(Objects::nonNull)
                .max(Comparator.naturalOrder())
                .orElse(null);
        Integer latestVersionNo = submissions.stream()
                .map(SubmissionRecord::versionNo)
                .max(Integer::compareTo)
                .orElse(null);
        return new StudentRowView(
                receiver.studentId(),
                receiver.studentNo(),
                receiver.studentName(),
                resolveStatus(receiver),
                latestVersionNo,
                submissions.size(),
                firstSubmittedAt(receiver),
                lastSubmittedAt,
                firstReviewDecidedAt(receiver)
        );
    }

    static StudentStatus resolveStatus(ReceiverRecord receiver) {
        List<SubmissionRecord> submissions = receiver.submissions();
        if (submissions.isEmpty()) {
            return StudentStatus.PENDING_SUBMIT;
        }
        SubmissionRecord latest = submissions.stream()
                .max(Comparator.comparingInt(SubmissionRecord::versionNo))
                .orElseThrow();
        if (latest.review() == null) {
            return StudentStatus.PENDING_REVIEW;
        }
        return latest.review().result() == ReviewRecord.ReviewResult.PASSED
                ? StudentStatus.PASSED
                : StudentStatus.RETURNED;
    }

    static OffsetDateTime firstSubmittedAt(ReceiverRecord receiver) {
        return receiver.submissions().stream()
                .map(SubmissionRecord::submittedAt)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    static OffsetDateTime firstReviewDecidedAt(ReceiverRecord receiver) {
        return receiver.submissions().stream()
                .map(SubmissionRecord::review)
                .filter(Objects::nonNull)
                .map(ReviewRecord::decidedAt)
                .filter(Objects::nonNull)
                .min(Comparator.naturalOrder())
                .orElse(null);
    }

    static RateView rate(int numerator, int denominator) {
        if (denominator == 0) {
            return new RateView(numerator, denominator, null);
        }
        double percent = Math.round(numerator * 1000.0 / denominator) / 10.0;
        return new RateView(numerator, denominator, percent);
    }

    private static String dataSource(boolean simulated) {
        return simulated ? DATA_SOURCE_SAMPLE : DATA_SOURCE_REAL;
    }
}
