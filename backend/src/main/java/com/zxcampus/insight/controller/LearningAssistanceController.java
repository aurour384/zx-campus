package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.service.LearningAssistanceService;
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
@RequestMapping("/api/v1/insight/learning-assistance")
@Tag(name = "insight-学习与求职辅助", description = "丙07 · I12、I02 答疑、模拟面试、简历辅助与岗位匹配服务结果")
public class LearningAssistanceController {

    private final LearningAssistanceService service;

    public LearningAssistanceController(LearningAssistanceService service) {
        this.service = service;
    }

    @PostMapping("/qa")
    @Operation(summary = "学习答疑：仅使用选定材料，返回依据与缺口")
    public LearningAssistResultView qa(@Valid @RequestBody LearningAssistRequest request) {
        return service.qa(request);
    }

    @PostMapping("/interview")
    @Operation(summary = "模拟面试：需选择平台岗位或填写岗位要求")
    public LearningAssistResultView interview(@Valid @RequestBody LearningAssistRequest request) {
        return service.interview(request);
    }

    @PostMapping("/resume")
    @Operation(summary = "简历辅助：仅使用选定材料，不虚构经历")
    public LearningAssistResultView resume(@Valid @RequestBody LearningAssistRequest request) {
        return service.resume(request);
    }

    @PostMapping("/job-match")
    @Operation(summary = "岗位匹配：平台岗位或自填要求，返回匹配依据与欠缺的证据")
    public LearningAssistResultView jobMatch(@Valid @RequestBody LearningAssistRequest request) {
        return service.jobMatch(request);
    }

    @GetMapping("/records")
    @Operation(summary = "本人的辅助服务记录（结果只返回本人）")
    public List<LearningAssistResultView> listRecords(
            @RequestParam String studentId, @RequestParam String viewerId) {
        return service.listRecords(studentId, viewerId);
    }

    @GetMapping("/records/{id}")
    @Operation(summary = "辅助服务记录详情（结果只返回本人）")
    public LearningAssistResultView detailRecord(@PathVariable long id, @RequestParam String viewerId) {
        return service.detailRecord(id, viewerId);
    }
}
