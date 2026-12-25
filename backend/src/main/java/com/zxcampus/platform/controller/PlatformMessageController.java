package com.zxcampus.platform.controller;

import com.zxcampus.platform.dto.MessageCreateRequest;
import com.zxcampus.platform.dto.MessageView;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformMessageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform/messages")
@Tag(name = "platform-消息待办", description = "丁04 · G03/G04 消息、待办深链与已读/办结")
public class PlatformMessageController {

    private final PlatformMessageService service;

    public PlatformMessageController(PlatformMessageService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "创建消息/待办事件；同一接收人+eventKey 幂等")
    public ResponseEntity<MessageView> create(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody MessageCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(principal, request));
    }

    @GetMapping
    @Operation(summary = "当前账号消息/待办；filter=all/unread/todo")
    public List<MessageView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false, defaultValue = "all") String filter,
            @RequestParam(required = false) Integer limit) {
        return service.list(principal, filter, limit);
    }

    @PostMapping("/{messageId}/read")
    @Operation(summary = "标记已读；不改变待办办结状态")
    public MessageView markRead(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String messageId) {
        return service.markRead(principal, messageId);
    }

    @PostMapping("/{messageId}/complete")
    @Operation(summary = "办结待办；与已读分开记录")
    public MessageView complete(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String messageId) {
        return service.complete(principal, messageId);
    }
}
