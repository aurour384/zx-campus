package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxcampus.insight.entity.TeachingEvidenceEntity;
import com.zxcampus.insight.entity.TeachingIssueEntity;
import com.zxcampus.insight.mapper.TeachingEvidenceMapper;
import com.zxcampus.insight.mapper.TeachingIssueMapper;
import com.zxcampus.insight.port.EvidenceOutcome;
import com.zxcampus.insight.port.TeachingEvidence;
import com.zxcampus.insight.port.TeachingIssue;
import com.zxcampus.insight.port.TeachingIssueRepository;
import com.zxcampus.insight.port.TeachingIssueStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class MybatisTeachingIssueRepository implements TeachingIssueRepository {

    private final TeachingIssueMapper issueMapper;
    private final TeachingEvidenceMapper evidenceMapper;

    public MybatisTeachingIssueRepository(TeachingIssueMapper issueMapper, TeachingEvidenceMapper evidenceMapper) {
        this.issueMapper = issueMapper;
        this.evidenceMapper = evidenceMapper;
    }

    @Override
    public TeachingIssue saveIssue(TeachingIssue issue) {
        TeachingIssueEntity entity = toEntity(issue);
        issueMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public TeachingIssue updateIssue(TeachingIssue issue) {
        TeachingIssueEntity entity = toEntity(issue);
        issueMapper.updateById(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<TeachingIssue> findIssueById(long id) {
        return Optional.ofNullable(issueMapper.selectById(id)).map(this::toRecord);
    }

    @Override
    public List<TeachingIssue> findAllIssues() {
        return issueMapper.selectList(
                new LambdaQueryWrapper<TeachingIssueEntity>().orderByDesc(TeachingIssueEntity::getId))
                .stream().map(this::toRecord).toList();
    }

    @Override
    public TeachingEvidence saveEvidence(TeachingEvidence evidence) {
        TeachingEvidenceEntity entity = toEntity(evidence);
        evidenceMapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public TeachingEvidence updateEvidence(TeachingEvidence evidence) {
        TeachingEvidenceEntity entity = toEntity(evidence);
        evidenceMapper.updateById(entity);
        return toRecord(entity);
    }

    @Override
    public List<TeachingEvidence> findEvidenceList(long issueId) {
        return evidenceMapper.selectList(new LambdaQueryWrapper<TeachingEvidenceEntity>()
                .eq(TeachingEvidenceEntity::getIssueId, issueId)
                .orderByAsc(TeachingEvidenceEntity::getId))
                .stream().map(this::toRecord).toList();
    }

    private TeachingIssueEntity toEntity(TeachingIssue issue) {
        TeachingIssueEntity entity = new TeachingIssueEntity();
        entity.setId(issue.id());
        entity.setScopeType(issue.scopeType());
        entity.setScopeRef(issue.scopeRef());
        entity.setTitle(issue.title());
        entity.setDescription(issue.description());
        entity.setRecordType(issue.recordType());
        entity.setRecordRef(issue.recordRef());
        entity.setTeacherId(issue.teacherId());
        entity.setRequirement(issue.requirement());
        entity.setStatus(issue.status().name());
        entity.setCreatedBy(issue.createdBy());
        entity.setFollowUpReason(issue.followUpReason());
        entity.setClosedBy(issue.closedBy());
        entity.setClosedAt(issue.closedAt());
        entity.setCloseType(issue.closeType());
        entity.setCloseNote(issue.closeNote());
        entity.setCreatedAt(issue.createdAt());
        entity.setUpdatedAt(issue.updatedAt());
        return entity;
    }

    private TeachingIssue toRecord(TeachingIssueEntity entity) {
        return new TeachingIssue(
                entity.getId(), entity.getScopeType(), entity.getScopeRef(), entity.getTitle(),
                entity.getDescription(), entity.getRecordType(), entity.getRecordRef(), entity.getTeacherId(),
                entity.getRequirement(), TeachingIssueStatus.valueOf(entity.getStatus()), entity.getCreatedBy(),
                entity.getFollowUpReason(), entity.getClosedBy(), entity.getClosedAt(), entity.getCloseType(),
                entity.getCloseNote(), entity.getCreatedAt(), entity.getUpdatedAt());
    }

    private TeachingEvidenceEntity toEntity(TeachingEvidence evidence) {
        TeachingEvidenceEntity entity = new TeachingEvidenceEntity();
        entity.setId(evidence.id());
        entity.setIssueId(evidence.issueId());
        entity.setEvidenceType(evidence.evidenceType());
        entity.setEvidenceRef(evidence.evidenceRef());
        entity.setDescription(evidence.description());
        entity.setSubmittedBy(evidence.submittedBy());
        entity.setOutcome(evidence.outcome().name());
        entity.setSubmittedAt(evidence.submittedAt());
        entity.setReviewedAt(evidence.reviewedAt());
        return entity;
    }

    private TeachingEvidence toRecord(TeachingEvidenceEntity entity) {
        return new TeachingEvidence(
                entity.getId(), entity.getIssueId(), entity.getEvidenceType(), entity.getEvidenceRef(),
                entity.getDescription(), entity.getSubmittedBy(), EvidenceOutcome.valueOf(entity.getOutcome()),
                entity.getSubmittedAt(), entity.getReviewedAt());
    }
}
