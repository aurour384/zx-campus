package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.CreateTeachingIssueRequest;
import com.zxcampus.insight.dto.ReviewTeachingIssueRequest;
import com.zxcampus.insight.dto.SubmitTeachingEvidenceRequest;
import com.zxcampus.insight.dto.TeachingIssueView;
import com.zxcampus.insight.port.TeachingIssueStatus;
import com.zxcampus.insight.service.TeachingSupervisionService;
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
@RequestMapping("/api/v1/insight/teaching-supervision/issues")
@Tag(name = "insight-教学监督与改进", description = "丙02 · A17、A18、T12 问题指派、改进证据与复核办结")
public class TeachingSupervisionController {

    private final TeachingSupervisionService service;

    public TeachingSupervisionController(TeachingSupervisionService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "关联原记录发现问题并指派负责老师、说明改进要求")
    public TeachingIssueView create(@Valid @RequestBody CreateTeachingIssueRequest request) {
        return service.create(request);
    }

    @GetMapping
    @Operation(summary = "按教学档案入口、负责老师或状态查询问题")
    public List<TeachingIssueView> list(
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) String scopeRef,
            @RequestParam(required = false) String teacherId,
            @RequestParam(required = false) TeachingIssueStatus status) {
        return service.list(scopeType, scopeRef, teacherId, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "问题详情与历次改进证据")
    public TeachingIssueView detail(@PathVariable long id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/evidence")
    @Operation(summary = "老师提交修订教案、后续授课记录或辅导说明；提交不自动办结")
    public TeachingIssueView submitEvidence(
            @PathVariable long id, @Valid @RequestBody SubmitTeachingEvidenceRequest request) {
        return service.submitEvidence(id, request);
    }

    @PostMapping("/{id}/review")
    @Operation(summary = "管理者复核：CLOSE 办结 / CONTINUE_FOLLOW_UP 继续跟进 / CLOSE_NO_IMPROVEMENT 无需改进直接结束")
    public TeachingIssueView review(
            @PathVariable long id, @Valid @RequestBody ReviewTeachingIssueRequest request) {
        return service.review(id, request);
    }
}
