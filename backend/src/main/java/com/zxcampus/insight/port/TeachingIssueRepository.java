package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

public interface TeachingIssueRepository {

    TeachingIssue saveIssue(TeachingIssue issue);

    TeachingIssue updateIssue(TeachingIssue issue);

    Optional<TeachingIssue> findIssueById(long id);

    List<TeachingIssue> findAllIssues();

    TeachingEvidence saveEvidence(TeachingEvidence evidence);

    TeachingEvidence updateEvidence(TeachingEvidence evidence);

    List<TeachingEvidence> findEvidenceList(long issueId);
}
