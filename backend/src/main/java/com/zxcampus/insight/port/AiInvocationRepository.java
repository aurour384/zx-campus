package com.zxcampus.insight.port;

import java.util.List;
import java.util.Optional;

public interface AiInvocationRepository {

    AiInvocation save(AiInvocation invocation);

    AiInvocation update(AiInvocation invocation);

    Optional<AiInvocation> findById(long id);

    List<AiInvocation> findAll(String bizType, String bizId, AiInvocationStatus status);

    AiInvocationAttempt saveAttempt(AiInvocationAttempt attempt);

    List<AiInvocationAttempt> findAttempts(long invocationId);
}
