package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

public interface AiWorkflowRepository {

    AiWorkflow saveWorkflow(AiWorkflow workflow);

    AiWorkflow updateWorkflow(AiWorkflow workflow);

    Optional<AiWorkflow> findWorkflowById(long id);

    Optional<AiWorkflow> findWorkflowByCode(String workflowCode);

    List<AiWorkflow> findAllWorkflows();

    AiWorkflowStep saveStep(AiWorkflowStep step);

    void deleteSteps(long workflowId);

    List<AiWorkflowStep> findSteps(long workflowId);
}
