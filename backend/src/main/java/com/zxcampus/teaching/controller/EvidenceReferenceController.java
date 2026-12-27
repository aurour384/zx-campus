package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.EvidenceReferenceView;
import com.zxcampus.teaching.service.EvidenceReferenceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 乙侧证据引用取数：供丙02 教学监督关联原记录与改进证据使用。 */
@RestController
@RequestMapping("/api/v1/teaching")
@Tag(name = "teaching-证据引用", description = "授课记录、提交版本与审核结论的统一引用编号与取数")
public class EvidenceReferenceController {

    private final EvidenceReferenceService service;

    public EvidenceReferenceController(EvidenceReferenceService service) {
        this.service = service;
    }

    @GetMapping("/evidence-references")
    @Operation(summary = "可引用的证据列表（教师按班级范围，管理员全量）")
    public List<EvidenceReferenceView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String classId,
            @RequestParam(required = false) String sessionId,
            @RequestParam(required = false) String batchId,
            @RequestParam(required = false) String studentId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "50") int limit) {
        return service.list(principal, classId, sessionId, batchId, studentId, type, limit);
    }
}
