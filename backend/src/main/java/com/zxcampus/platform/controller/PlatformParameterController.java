package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.ParameterHistoryView;
import com.zxcampus.platform.dto.ParameterRestoreRequest;
import com.zxcampus.platform.dto.ParameterUpdateRequest;
import com.zxcampus.platform.dto.ParameterView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformParameterService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/parameters")
@Tag(name = "platform-参数", description = "丁03 · SYS05 参数版本与恢复")
public class PlatformParameterController {

    private final PlatformParameterService service;

    public PlatformParameterController(PlatformParameterService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "系统参数列表")
    public List<ParameterView> list(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.list(principal);
    }

    @GetMapping("/{key}/history")
    @Operation(summary = "参数历史版本")
    public List<ParameterHistoryView> history(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String key) {
        return service.history(principal, key);
    }

    @PutMapping("/{key}")
    @Operation(summary = "保存参数新版本；expectedVersion 过期返回 409")
    public ParameterView update(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String key,
            @Valid @RequestBody ParameterUpdateRequest request) {
        return service.update(principal, key, request);
    }

    @PostMapping("/{key}/restore")
    @Operation(summary = "恢复历史值并生成新版本；expectedVersion 过期返回 409")
    public ParameterView restore(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String key,
            @Valid @RequestBody ParameterRestoreRequest request) {
        return service.restore(principal, key, request);
    }
}
