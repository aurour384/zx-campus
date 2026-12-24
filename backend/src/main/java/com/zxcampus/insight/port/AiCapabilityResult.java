package com.zxcampus.insight.port;

public record AiCapabilityResult(
        boolean success,
        boolean simulated,
        String output,
        String errorCode,
        String errorMessage) {

    public static AiCapabilityResult succeeded(boolean simulated, String output) {
        return new AiCapabilityResult(true, simulated, output, null, null);
    }

    public static AiCapabilityResult failed(boolean simulated, String errorCode, String errorMessage) {
        return new AiCapabilityResult(false, simulated, null, errorCode, errorMessage);
    }
}
