package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.LearningAssistAskRequest;
import com.zxcampus.teaching.dto.LearningAssistRecordView;
import com.zxcampus.teaching.service.TeachingLearningAssistService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 乙07 · 3.16：学习答疑、模拟面试、简历辅助的业务入口（服务结果由丙07 提供）。 */
@RestController
@RequestMapping("/api/v1/teaching/learning-assistance")
public class LearningAssistController {

    private final TeachingLearningAssistService service;

    public LearningAssistController(TeachingLearningAssistService service) {
        this.service = service;
    }

    @PostMapping("/qa")
    public ResponseEntity<LearningAssistRecordView> qa(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistAskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.qa(principal, request));
    }

    @PostMapping("/interview")
    public ResponseEntity<LearningAssistRecordView> interview(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistAskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.interview(principal, request));
    }

    @PostMapping("/resume")
    public ResponseEntity<LearningAssistRecordView> resume(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LearningAssistAskRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.resume(principal, request));
    }

    @GetMapping("/records")
    public List<LearningAssistRecordView> records(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String serviceType) {
        return service.records(principal, serviceType);
    }
}
