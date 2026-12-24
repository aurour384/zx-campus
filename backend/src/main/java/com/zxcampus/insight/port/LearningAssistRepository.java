package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

public interface LearningAssistRepository {

    LearningAssistRecord save(LearningAssistRecord record);

    Optional<LearningAssistRecord> findById(long id);

    List<LearningAssistRecord> findByStudent(String studentId);
}
