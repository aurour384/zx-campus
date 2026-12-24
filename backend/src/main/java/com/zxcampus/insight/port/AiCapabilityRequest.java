package com.zxcampus.insight.port;

public record AiCapabilityRequest(
        String bizType,
        String bizId,
        String capabilityCode,
        String capabilityVersion,
        String inputVersion,
        String inputPayload) {
}
