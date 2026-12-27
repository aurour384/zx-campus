package com.zxcampus.teaching.dto;

import java.time.OffsetDateTime;

/**
 * 丙02 教学监督证据引用（3.14 · A17/A18/T12）。
 * referenceNo 为教学域统一引用编号，可直接写入 insight_teaching_issue.record_ref
 * 或 insight_teaching_evidence.evidence_ref；detailPath 指向可复核的取数接口。
 */
public record EvidenceReferenceView(
        String referenceNo,
        String recordType,
        String sourceId,
        String classId,
        String studentId,
        String batchId,
        String sessionId,
        String title,
        String summary,
        OffsetDateTime occurredAt,
        String detailPath) {
}
