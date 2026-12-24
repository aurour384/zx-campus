package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.TeachingEvidence;
import java.time.LocalDateTime;

public record TeachingEvidenceView(
        Long id,
        String evidenceType,
        String evidenceRef,
        String description,
        String submittedBy,
        String outcome,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt) {

    public static TeachingEvidenceView from(TeachingEvidence evidence) {
        return new TeachingEvidenceView(
                evidence.id(), evidence.evidenceType(), evidence.evidenceRef(), evidence.description(),
                evidence.submittedBy(), evidence.outcome().name(), evidence.submittedAt(), evidence.reviewedAt());
    }
}
