package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.CreateRecordingEvaluationRequest;
import com.zxcampus.insight.dto.RecordingEvaluationView;
import com.zxcampus.insight.dto.WorkflowOperatorRequest;
import com.zxcampus.insight.service.RecordingEvaluationService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/recording-evaluations")
@Tag(name = "insight-录屏转写与评价", description = "丙06 · I05、I04 转写成功后评价，评价失败单独重试")
public class RecordingEvaluationController {

    private final RecordingEvaluationService service;
    private final PlatformAccessService accessService;

    public RecordingEvaluationController(
            RecordingEvaluationService service, PlatformAccessService accessService) {
        this.service = service;
        this.accessService = accessService;
    }

    @PostMapping
    @Operation(summary = "提交录屏引用：先转写，转写成功后自动评价一次")
    public RecordingEvaluationView create(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody CreateRecordingEvaluationRequest request) {
        accessService.requireAdmin(principal);
        return service.create(request);
    }

    @GetMapping
    @Operation(summary = "按录屏引用查询处理状态")
    public List<RecordingEvaluationView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String recordingId) {
        accessService.requireAdmin(principal);
        return service.list(recordingId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "录屏评价详情与各次评价尝试")
    public RecordingEvaluationView detail(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable long id) {
        accessService.requireAdmin(principal);
        return service.detail(id);
    }

    @PostMapping("/{id}/evaluate")
    @Operation(summary = "对已转写成功的录屏执行评价（转写成功后才能评价）")
    public RecordingEvaluationView evaluate(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long id, @Valid @RequestBody WorkflowOperatorRequest request) {
        accessService.requireAdmin(principal);
        return service.evaluate(id, request);
    }

    @PostMapping("/{id}/retry-evaluation")
    @Operation(summary = "评价失败只重试评价，不重复上传视频、不重新转写")
    public RecordingEvaluationView retryEvaluation(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long id, @Valid @RequestBody WorkflowOperatorRequest request) {
        accessService.requireAdmin(principal);
        return service.retryEvaluation(id, request);
    }

    @PostMapping("/{id}/retry-transcribe")
    @Operation(summary = "转写失败可重试转写，不重复上传视频")
    public RecordingEvaluationView retryTranscribe(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long id, @Valid @RequestBody WorkflowOperatorRequest request) {
        accessService.requireAdmin(principal);
        return service.retryTranscribe(id, request);
    }
}
