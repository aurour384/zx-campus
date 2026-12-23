package com.zxcampus.insight.dto;

import com.zxcampus.insight.port.AiWorkflow;
import com.zxcampus.insight.port.AiWorkflowStep;
import java.time.LocalDateTime;
import java.util.List;

public record AiWorkflowView(
        Long id,
        String workflowCode,
        String name,
        String purpose,
        String scene,
        String status,
        String verifiedBy,
        LocalDateTime verifiedAt,
        String verifyMessage,
        String publishedBy,
        LocalDateTime publishedAt,
        String disabledBy,
        LocalDateTime disabledAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<StepView> steps) {

    public record StepView(
            int stepOrder,
            String skillCode,
            String skillVersion,
            String inputSource,
            String outputTarget) {
    }

    public static AiWorkflowView from(AiWorkflow workflow, List<AiWorkflowStep> steps) {
        return new AiWorkflowView(
                workflow.id(), workflow.workflowCode(), workflow.name(), workflow.purpose(), workflow.scene(),
                workflow.status().name(), workflow.verifiedBy(), workflow.verifiedAt(), workflow.verifyMessage(),
                workflow.publishedBy(), workflow.publishedAt(), workflow.disabledBy(), workflow.disabledAt(),
                workflow.createdAt(), workflow.updatedAt(),
                steps.stream()
                        .map(step -> new StepView(step.stepOrder(), step.skillCode(), step.skillVersion(),
                                step.inputSource(), step.outputTarget()))
                        .toList());
    }
}
