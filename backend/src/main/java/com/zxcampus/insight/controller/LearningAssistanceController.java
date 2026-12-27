package com.zxcampus.insight.controller;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.service.LearningAssistanceService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.support.TeachingAccess;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 丙07 旧版直连接口。保留兼容，但学生身份一律以当前登录人为准：
 * 请求里的 studentId/viewerId 只允许与本人一致（不一致 403），不允许越权读写他人记录。
 * 页面实际走乙侧入口 /api/v1/teaching/learning-assistance（按登录身份取材料）。
 */
@RestController
@RequestMapping("/api/v1/insight/learning-assistance")
@Tag(name = "insight-学习与求职辅助", description = "丙07 · I12、I02 答疑、模拟面试、简历辅助与岗位匹配服务结果")
public class LearningAssistanceController {

    private final LearningAssistanceService service;
    private final TeachingAccess teachingAccess;

    public LearningAssistanceController(
            LearningAssistanceService service, TeachingAccess teachingAccess) {
        this.service = service;
        this.teachingAccess = teachingAccess;
    }

    @PostMapping("/qa")
    @Operation(summary = "学习答疑：仅使用选定材料，返回依据与缺口")
    public LearningAssistResultView qa(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistRequest request) {
        return service.qa(ownRequest(principal, request));
    }

    @PostMapping("/interview")
    @Operation(summary = "模拟面试：需选择平台岗位或填写岗位要求")
    public LearningAssistResultView interview(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistRequest request) {
        return service.interview(ownRequest(principal, request));
    }

    @PostMapping("/resume")
    @Operation(summary = "简历辅助：仅使用选定材料，不虚构经历")
    public LearningAssistResultView resume(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistRequest request) {
        return service.resume(ownRequest(principal, request));
    }

    @PostMapping("/job-match")
    @Operation(summary = "岗位匹配：平台岗位或自填要求，返回匹配依据与欠缺的证据")
    public LearningAssistResultView jobMatch(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistRequest request) {
        return service.jobMatch(ownRequest(principal, request));
    }

    @GetMapping("/records")
    @Operation(summary = "本人的辅助服务记录（结果只返回本人）")
    public List<LearningAssistResultView> listRecords(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String viewerId) {
        String ownId = ownStudentId(principal);
        requireOwnId(studentId, ownId);
        requireOwnId(viewerId, ownId);
        return service.listRecords(ownId, ownId);
    }

    @GetMapping("/records/{id}")
    @Operation(summary = "辅助服务记录详情（结果只返回本人）")
    public LearningAssistResultView detailRecord(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable long id,
            @RequestParam(required = false) String viewerId) {
        String ownId = ownStudentId(principal);
        requireOwnId(viewerId, ownId);
        return service.detailRecord(id, ownId);
    }

    private LearningAssistRequest ownRequest(
            PlatformUserPrincipal principal, LearningAssistRequest request) {
        String ownId = ownStudentId(principal);
        requireOwnId(request.studentId(), ownId);
        requireOwnId(request.viewerId(), ownId);
        return new LearningAssistRequest(
                ownId,
                ownId,
                request.positionRef(),
                request.jobRequirement(),
                request.selectedMaterials(),
                request.inputText());
    }

    private String ownStudentId(PlatformUserPrincipal principal) {
        return String.valueOf(teachingAccess.requireStudent(principal).studentId());
    }

    private static void requireOwnId(String claimed, String ownId) {
        if (claimed != null && !claimed.isBlank() && !ownId.equals(claimed.trim())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "LEARNING_ASSIST_NOT_OWNER", "结果只返回本人");
        }
    }
}
