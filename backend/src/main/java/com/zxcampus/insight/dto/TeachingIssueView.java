package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.TeachingEvidence;
import com.zxcampus.insight.port.TeachingIssue;
import java.time.LocalDateTime;
import java.util.List;

public record TeachingIssueView(
        Long id,
        String scopeType,
        String scopeRef,
        String title,
        String description,
        String recordType,
        String recordRef,
        String teacherId,
        String requirement,
        String status,
        String createdBy,
        String followUpReason,
        String closedBy,
        LocalDateTime closedAt,
        String closeType,
        String closeNote,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<TeachingEvidenceView> evidences) {

    public static TeachingIssueView from(TeachingIssue issue, List<TeachingEvidence> evidences) {
        return new TeachingIssueView(
                issue.id(), issue.scopeType(), issue.scopeRef(), issue.title(), issue.description(),
                issue.recordType(), issue.recordRef(), issue.teacherId(), issue.requirement(),
                issue.status().name(), issue.createdBy(), issue.followUpReason(), issue.closedBy(),
                issue.closedAt(), issue.closeType(), issue.closeNote(), issue.createdAt(), issue.updatedAt(),
                evidences.stream().map(TeachingEvidenceView::from).toList());
    }
}
