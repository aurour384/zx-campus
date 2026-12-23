package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.AiWorkflowRunView;
import com.zxcampus.insight.dto.AiWorkflowVerifyView;
import com.zxcampus.insight.dto.AiWorkflowView;
import com.zxcampus.insight.dto.CreateAiWorkflowRequest;
import com.zxcampus.insight.dto.InvokeAiWorkflowRequest;
import com.zxcampus.insight.dto.SaveAiWorkflowStepsRequest;
import com.zxcampus.insight.dto.WorkflowOperatorRequest;
import com.zxcampus.insight.service.AiWorkflowService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/ai-workflows")
@Tag(name = "insight-AI能力编排", description = "丙05 · I09、I10 编排、联调、发布与停用")
public class AiWorkflowController {

    private final AiWorkflowService service;

    public AiWorkflowController(AiWorkflowService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "编排列表")
    public List<AiWorkflowView> list() {
        return service.list();
    }

    @PostMapping
    @Operation(summary = "新建编排草稿")
    public AiWorkflowView create(@Valid @RequestBody CreateAiWorkflowRequest request) {
        return service.create(request);
    }

    @GetMapping("/{id}")
    @Operation(summary = "编排详情与步骤")
    public AiWorkflowView detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PutMapping("/{id}/steps")
    @Operation(summary = "保存编排步骤，修改后需重新联调")
    public AiWorkflowView saveSteps(
            @PathVariable long id, @Valid @RequestBody SaveAiWorkflowStepsRequest request) {
        return service.saveSteps(id, request);
    }

    @PostMapping("/{id}/verify")
    @Operation(summary = "联调：逐步核对读取资料、技能版本与输出去向")
    public AiWorkflowVerifyView verify(
            @PathVariable long id, @Valid @RequestBody WorkflowOperatorRequest request) {
        return service.verify(id, request);
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "发布：测试权与发布权独立，发布人不能与联调测试人相同")
    public AiWorkflowView publish(
            @PathVariable long id, @Valid @RequestBody WorkflowOperatorRequest request) {
        return service.publish(id, request);
    }

    @PostMapping("/{id}/disable")
    @Operation(summary = "停用：停用后不能接收新调用")
    public AiWorkflowView disable(
            @PathVariable long id, @Valid @RequestBody WorkflowOperatorRequest request) {
        return service.disable(id, request);
    }

    @PostMapping("/{id}/invoke")
    @Operation(summary = "按已发布编排发起一次调用（模拟能力）")
    public AiWorkflowRunView invoke(
            @PathVariable long id, @Valid @RequestBody InvokeAiWorkflowRequest request) {
        return service.invoke(id, request);
    }
}
