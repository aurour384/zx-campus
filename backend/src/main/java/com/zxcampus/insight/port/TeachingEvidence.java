package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record TeachingEvidence(
        Long id,
        Long issueId,
        String evidenceType,
        String evidenceRef,
        String description,
        String submittedBy,
        EvidenceOutcome outcome,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt) {

    public TeachingEvidence withOutcome(EvidenceOutcome newOutcome, LocalDateTime now) {
        return new TeachingEvidence(id, issueId, evidenceType, evidenceRef, description, submittedBy,
                newOutcome, submittedAt, now);
    }
}
