package com.zxcampus.insight.controller;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.CreateTeachingIssueRequest;
import com.zxcampus.insight.dto.ReviewTeachingIssueRequest;
import com.zxcampus.insight.dto.SubmitTeachingEvidenceRequest;
import com.zxcampus.insight.dto.TeachingIssueView;
import com.zxcampus.insight.port.TeachingIssueStatus;
import com.zxcampus.insight.service.TeachingSupervisionService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.teaching.support.TeachingAccess;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    private final PlatformAccessService accessService;
    private final TeachingAccess teachingAccess;

    public TeachingSupervisionController(
            TeachingSupervisionService service,
            PlatformAccessService accessService,
            TeachingAccess teachingAccess) {
        this.service = service;
        this.accessService = accessService;
        this.teachingAccess = teachingAccess;
    }

    @PostMapping
    @Operation(summary = "关联原记录发现问题并指派负责老师、说明改进要求")
    public TeachingIssueView create(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody CreateTeachingIssueRequest request) {
        // 问题指派属于管理者职责，仅管理员可新建。
        accessService.requireAdmin(principal);
        return service.create(request);
    }

    @GetMapping
    @Operation(summary = "按教学档案入口、负责老师或状态查询问题")
    public List<TeachingIssueView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String scopeType,
            @RequestParam(required = false) String scopeRef,
            @RequestParam(required = false) String teacherId,
            @RequestParam(required = false) TeachingIssueStatus status) {
        accessService.requireAdminOrTeacher(principal);
        if (accessService.isAdmin(principal)) {
            return service.list(scopeType, scopeRef, teacherId, status);
        }
        // 教师只能看到指派给本人的问题；传入他人 teacherId 直接拒绝。
        String ownTeacherId = String.valueOf(teachingAccess.requireTeacher(principal));
        if (teacherId != null && !teacherId.isBlank() && !ownTeacherId.equals(teacherId.trim())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "教师只能查看指派给本人的问题");
        }
        return service.list(scopeType, scopeRef, ownTeacherId, status);
    }

    @GetMapping("/{id}")
    @Operation(summary = "问题详情与历次改进证据")
    public TeachingIssueView detail(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable long id) {
        accessService.requireAdminOrTeacher(principal);
        TeachingIssueView view = service.detail(id);
        if (!accessService.isAdmin(principal)) {
            requireOwnIssue(principal, view);
        }
        return view;
    }

    @PostMapping("/{id}/evidence")
    @Operation(summary = "老师提交修订教案、后续授课记录或辅导说明；提交不自动办结")
    public TeachingIssueView submitEvidence(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long id, @Valid @RequestBody SubmitTeachingEvidenceRequest request) {
        accessService.requireAdminOrTeacher(principal);
        if (!accessService.isAdmin(principal)) {
            requireOwnIssue(principal, service.detail(id));
        }
        return service.submitEvidence(id, request);
    }

    @PostMapping("/{id}/review")
    @Operation(summary = "管理者复核：CLOSE 办结 / CONTINUE_FOLLOW_UP 继续跟进 / CLOSE_NO_IMPROVEMENT 无需改进直接结束")
    public TeachingIssueView review(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long id, @Valid @RequestBody ReviewTeachingIssueRequest request) {
        // 核对与办结属于管理者职责，仅管理员可复核。
        accessService.requireAdmin(principal);
        return service.review(id, request);
    }

    private void requireOwnIssue(PlatformUserPrincipal principal, TeachingIssueView view) {
        String ownTeacherId = String.valueOf(teachingAccess.requireTeacher(principal));
        if (!Objects.equals(ownTeacherId, view.teacherId())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "教师只能处理指派给本人的问题");
        }
    }
}
