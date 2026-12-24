package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.AiInvocationDetailView;
import com.zxcampus.insight.dto.AiInvocationView;
import com.zxcampus.insight.dto.ConfirmAiInvocationRequest;
import com.zxcampus.insight.dto.CreateAiInvocationRequest;
import com.zxcampus.insight.dto.LateResultRequest;
import com.zxcampus.insight.port.AiInvocationStatus;
import com.zxcampus.insight.service.AiInvocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/ai-invocations")
@Tag(name = "insight-AI调用追溯", description = "丙03 · I11 统一调用入口与追溯")
public class AiInvocationController {

    private final AiInvocationService service;

    public AiInvocationController(AiInvocationService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "发起一次 AI 能力调用并记录追溯信息")
    public AiInvocationDetailView create(@Valid @RequestBody CreateAiInvocationRequest request) {
        return service.create(request);
    }

    @GetMapping
    @Operation(summary = "按业务对象与处理状态查询调用记录")
    public List<AiInvocationView> list(
            @RequestParam(required = false) String bizType,
            @RequestParam(required = false) String bizId,
            @RequestParam(required = false) AiInvocationStatus status) {
        return service.list(bizType, bizId, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "调用记录详情与各次尝试")
    public AiInvocationDetailView detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/retry")
    @Operation(summary = "重试失败的调用，保留各次结果与原因")
    public AiInvocationDetailView retry(@PathVariable long id) {
        return service.retry(id);
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "人工确认处理结果；确认后迟到的结果单独留存")
    public AiInvocationDetailView confirm(
            @PathVariable long id, @Valid @RequestBody ConfirmAiInvocationRequest request) {
        return service.confirm(id, request);
    }

    @PostMapping("/{id}/late-result")
    @Operation(summary = "登记人工确认后迟到的结果，不覆盖确认版")
    public AiInvocationDetailView lateResult(
            @PathVariable long id, @Valid @RequestBody LateResultRequest request) {
        return service.recordLateResult(id, request);
    }
}
