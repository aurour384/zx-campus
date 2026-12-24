package com.zxcampus.insight.dto;

import java.util.List;

public record AiInvocationDetailView(
        AiInvocationView invocation,
        List<AiAttemptView> attempts) {
}
