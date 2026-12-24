package com.zxcampus.insight.dto;

import java.util.List;

public record AiWorkflowRunView(
        Long workflowId,
        String workflowCode,
        boolean success,
        List<StepRun> steps) {

    public record StepRun(
            int stepOrder,
            String skillCode,
            String skillVersion,
            String outputTarget,
            boolean success,
            String output,
            String errorCode,
            String errorMessage,
            boolean simulated) {
    }
}
