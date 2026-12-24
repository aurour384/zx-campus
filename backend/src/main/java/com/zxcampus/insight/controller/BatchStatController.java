package com.zxcampus.insight.controller;

import com.zxcampus.insight.dto.BatchStatisticsView;
import com.zxcampus.insight.dto.BatchSummaryView;
import com.zxcampus.insight.dto.StudentDetailView;
import com.zxcampus.insight.dto.StudentPageView;
import com.zxcampus.insight.dto.StudentStatus;
import com.zxcampus.insight.service.BatchStatService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/insight/batches")
@Tag(name = "insight-作业批次统计", description = "丙01 · A16 管理待办与统计")
public class BatchStatController {

    private final BatchStatService service;

    public BatchStatController(BatchStatService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "可统计的作业批次列表")
    public List<BatchSummaryView> listBatches(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listBatches(principal);
    }

    @GetMapping("/{batchId}/statistics")
    @Operation(summary = "批次统计：提交率、通过率、首次批改耗时")
    public BatchStatisticsView statistics(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String batchId) {
        return service.getStatistics(principal, batchId);
    }

    @GetMapping("/{batchId}/students")
    @Operation(summary = "批次接收人名单，支持按状态筛选与姓名/学号查询")
    public StudentPageView students(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String batchId,
            @RequestParam(required = false) StudentStatus status,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return service.listStudents(principal, batchId, status, keyword, page, pageSize);
    }

    @GetMapping("/{batchId}/students/{studentId}")
    @Operation(summary = "单个学生在该批次的历次提交与审核记录")
    public StudentDetailView studentDetail(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String batchId, @PathVariable String studentId) {
        return service.getStudentDetail(principal, batchId, studentId);
    }
}
