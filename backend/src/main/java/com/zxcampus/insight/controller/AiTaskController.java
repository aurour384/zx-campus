package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.AiTaskView;
import com.zxcampus.insight.service.AiTaskService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/ai-tasks")
@Tag(name = "insight-AI异步任务", description = "丙03/丙06 · MySQL 任务表 + 有界线程池：查询任务编号对应状态")
public class AiTaskController {

    private final AiTaskService service;

    public AiTaskController(AiTaskService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    @Operation(summary = "按任务编号查询异步任务状态（QUEUED/RUNNING/SUCCEEDED/FAILED）")
    public AiTaskView detail(@PathVariable long id) {
        return service.task(id);
    }
}
