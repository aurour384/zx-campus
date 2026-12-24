package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.AuditLogView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.platform.service.PlatformAuditLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/audit-logs")
@Tag(name = "platform-审计日志", description = "丁05 · SYS06/SYS07 登录与操作审计")
public class PlatformAuditLogController {

    private final PlatformAuditLogService service;
    private final PlatformAccessService accessService;

    public PlatformAuditLogController(PlatformAuditLogService service, PlatformAccessService accessService) {
        this.service = service;
        this.accessService = accessService;
    }

    @GetMapping
    @Operation(summary = "管理员查询登录/操作审计日志；普通教学身份不可查询")
    public List<AuditLogView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String result,
            @RequestParam(required = false) String targetType,
            @RequestParam(required = false) String targetId,
            @RequestParam(required = false) String actorUsername,
            @RequestParam(required = false) Integer limit) {
        accessService.requireAdmin(principal);
        return service.list(action, result, targetType, targetId, actorUsername, limit);
    }
}
