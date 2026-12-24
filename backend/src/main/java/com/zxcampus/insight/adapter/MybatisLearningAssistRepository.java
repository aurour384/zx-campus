package com.zxcampus.insight.adapter;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.zxcampus.insight.entity.LearningAssistRecordEntity;
import com.zxcampus.insight.mapper.LearningAssistRecordMapper;
import com.zxcampus.insight.port.LearningAssistRecord;
import com.zxcampus.insight.port.LearningAssistRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class MybatisLearningAssistRepository implements LearningAssistRepository {

    private final LearningAssistRecordMapper mapper;

    public MybatisLearningAssistRepository(LearningAssistRecordMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public LearningAssistRecord save(LearningAssistRecord record) {
        LearningAssistRecordEntity entity = toEntity(record);
        mapper.insert(entity);
        return toRecord(entity);
    }

    @Override
    public Optional<LearningAssistRecord> findById(long id) {
        return Optional.ofNullable(mapper.selectById(id)).map(this::toRecord);
    }

    @Override
    public List<LearningAssistRecord> findByStudent(String studentId) {
        return mapper.selectList(new LambdaQueryWrapper<LearningAssistRecordEntity>()
                .eq(LearningAssistRecordEntity::getStudentId, studentId)
                .orderByDesc(LearningAssistRecordEntity::getId))
                .stream().map(this::toRecord).toList();
    }

    private LearningAssistRecordEntity toEntity(LearningAssistRecord record) {
        LearningAssistRecordEntity entity = new LearningAssistRecordEntity();
        entity.setId(record.id());
        entity.setStudentId(record.studentId());
        entity.setViewerId(record.viewerId());
        entity.setServiceType(record.serviceType());
        entity.setPositionRef(record.positionRef());
        entity.setJobRequirement(record.jobRequirement());
        entity.setSelectedMaterials(record.selectedMaterials());
        entity.setInputText(record.inputText());
        entity.setResultText(record.resultText());
        entity.setEvidenceBasis(record.evidenceBasis());
        entity.setEvidenceGaps(record.evidenceGaps());
        entity.setSimulated(record.simulated());
        entity.setCreatedAt(record.createdAt());
        return entity;
    }

    private LearningAssistRecord toRecord(LearningAssistRecordEntity entity) {
        return new LearningAssistRecord(
                entity.getId(), entity.getStudentId(), entity.getViewerId(), entity.getServiceType(),
                entity.getPositionRef(), entity.getJobRequirement(), entity.getSelectedMaterials(),
                entity.getInputText(), entity.getResultText(), entity.getEvidenceBasis(), entity.getEvidenceGaps(),
                Boolean.TRUE.equals(entity.getSimulated()), entity.getCreatedAt());
    }
}
