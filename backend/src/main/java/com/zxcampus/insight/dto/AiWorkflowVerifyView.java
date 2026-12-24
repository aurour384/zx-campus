package com.zxcampus.insight.dto;

import java.util.List;

public record AiWorkflowVerifyView(
        AiWorkflowView workflow,
        List<StepCheck> checks) {

    public record StepCheck(
            int stepOrder,
            String skillCode,
            String skillVersion,
            String inputSource,
            String outputTarget,
            boolean success,
            String output,
            String errorMessage,
            boolean simulated) {
    }
}
