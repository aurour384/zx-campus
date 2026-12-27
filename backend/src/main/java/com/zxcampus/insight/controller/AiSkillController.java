package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.AiSkillVersionView;
import com.zxcampus.insight.dto.AiSkillView;
import com.zxcampus.insight.dto.CreateAiSkillRequest;
import com.zxcampus.insight.dto.CreateAiSkillVersionRequest;
import com.zxcampus.insight.dto.TestAiSkillVersionRequest;
import com.zxcampus.insight.service.AiSkillService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/ai-skills")
@Tag(name = "insight-智能体与技能目录", description = "丙04 · I01、I06 目录维护与单项版本测试")
public class AiSkillController {

    private final AiSkillService service;
    private final PlatformAccessService accessService;

    public AiSkillController(AiSkillService service, PlatformAccessService accessService) {
        this.service = service;
        this.accessService = accessService;
    }

    @GetMapping
    @Operation(summary = "智能体与技能目录")
    public List<AiSkillView> list(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        accessService.requireAdmin(principal);
        return service.listSkills();
    }

    @PostMapping
    @Operation(summary = "新增技能目录项")
    public AiSkillView create(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody CreateAiSkillRequest request) {
        accessService.requireAdmin(principal);
        return service.createSkill(request);
    }

    @GetMapping("/{skillId}")
    @Operation(summary = "技能详情与各版本")
    public AiSkillView detail(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable long skillId) {
        accessService.requireAdmin(principal);
        return service.detail(skillId);
    }

    @PostMapping("/{skillId}/versions")
    @Operation(summary = "创建版本草稿")
    public AiSkillView createVersion(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long skillId, @Valid @RequestBody CreateAiSkillVersionRequest request) {
        accessService.requireAdmin(principal);
        return service.createVersion(skillId, request);
    }

    @PostMapping("/{skillId}/versions/{version}/test")
    @Operation(summary = "单项版本测试；失败保留原因且不替换当前发布版")
    public AiSkillVersionView testVersion(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long skillId,
            @PathVariable String version,
            @Valid @RequestBody TestAiSkillVersionRequest request) {
        accessService.requireAdmin(principal);
        return service.testVersion(skillId, version, request);
    }
}
