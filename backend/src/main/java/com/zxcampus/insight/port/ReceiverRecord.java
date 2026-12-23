package com.zxcampus.insight.port;

import java.util.List;

public record ReceiverRecord(
        String studentId,
        String studentNo,
        String studentName,
        List<SubmissionRecord> submissions
) {
    public ReceiverRecord {
        submissions = submissions == null ? List.of() : List.copyOf(submissions);
    }
}
