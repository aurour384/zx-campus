package com.zxcampus.insight.port;

import java.time.LocalDateTime;

public record TeachingIssue(
        Long id,
        String scopeType,
        String scopeRef,
        String title,
        String description,
        String recordType,
        String recordRef,
        String teacherId,
        String requirement,
        TeachingIssueStatus status,
        String createdBy,
        String followUpReason,
        String closedBy,
        LocalDateTime closedAt,
        String closeType,
        String closeNote,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {

    public static TeachingIssue assigned(
            String scopeType, String scopeRef, String title, String description,
            String recordType, String recordRef, String teacherId, String requirement,
            String createdBy, LocalDateTime now) {
        return new TeachingIssue(null, scopeType, scopeRef, title, description, recordType, recordRef,
                teacherId, requirement, TeachingIssueStatus.ASSIGNED, createdBy, null, null, null, null, null, now, now);
    }

    public TeachingIssue withEvidenceSubmitted(LocalDateTime now) {
        return new TeachingIssue(id, scopeType, scopeRef, title, description, recordType, recordRef,
                teacherId, requirement, TeachingIssueStatus.EVIDENCE_SUBMITTED, createdBy, followUpReason,
                closedBy, closedAt, closeType, closeNote, createdAt, now);
    }

    public TeachingIssue withFollowUp(String reason, LocalDateTime now) {
        return new TeachingIssue(id, scopeType, scopeRef, title, description, recordType, recordRef,
                teacherId, requirement, TeachingIssueStatus.ASSIGNED, createdBy, reason,
                closedBy, closedAt, closeType, closeNote, createdAt, now);
    }

    public TeachingIssue withClosed(String newCloseType, String note, String operator, LocalDateTime now) {
        return new TeachingIssue(id, scopeType, scopeRef, title, description, recordType, recordRef,
                teacherId, requirement, TeachingIssueStatus.CLOSED, createdBy, followUpReason,
                operator, now, newCloseType, note, createdAt, now);
    }
}
