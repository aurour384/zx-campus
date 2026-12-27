package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.ImprovementPageView;
import com.zxcampus.insight.service.ImprovementTodoService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/todos")
@Tag(name = "insight-管理待办", description = "丙01 · A16 管理待办：改进待办统计与下钻名单")
public class ManagementTodoController {

    private final ImprovementTodoService service;

    public ManagementTodoController(ImprovementTodoService service) {
        this.service = service;
    }

    @GetMapping("/improvements")
    @Operation(summary = "改进待办：丙02 未办结改进任务计数与名单，可按班级/课程/批次筛选并分页")
    public ImprovementPageView improvements(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String classId,
            @RequestParam(required = false) String courseVersionId,
            @RequestParam(required = false) String batchId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return service.page(principal, classId, courseVersionId, batchId, page, pageSize);
    }
}
