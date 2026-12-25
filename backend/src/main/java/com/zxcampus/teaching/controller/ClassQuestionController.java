package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.ClassQuestionRequest;
import com.zxcampus.teaching.dto.ClassQuestionView;
import com.zxcampus.teaching.dto.QuestionFollowupRequest;
import com.zxcampus.teaching.service.ClassQuestionService;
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

/** 乙06 · S07/T11/A04：课堂疑问与跟进。 */
@RestController
@RequestMapping("/api/v1/teaching")
public class ClassQuestionController {

    private final ClassQuestionService service;

    public ClassQuestionController(ClassQuestionService service) {
        this.service = service;
    }

    @PostMapping("/class-questions")
    public ResponseEntity<ClassQuestionView> ask(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody ClassQuestionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.ask(principal, request));
    }

    @GetMapping("/class-questions/mine")
    public List<ClassQuestionView> mine(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.myQuestions(principal);
    }

    @GetMapping("/class-questions")
    public List<ClassQuestionView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String classId,
            @RequestParam(required = false) String courseVersionId,
            @RequestParam(required = false) String sessionId,
            @RequestParam(required = false) String status) {
        return service.list(principal, classId, courseVersionId, sessionId, status);
    }

    @GetMapping("/class-questions/{questionId}")
    public ClassQuestionView detail(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String questionId) {
        return service.detail(principal, questionId);
    }

    @PostMapping("/class-questions/{questionId}/followups")
    public ResponseEntity<ClassQuestionView> followUp(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String questionId,
            @Valid @RequestBody QuestionFollowupRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.followUp(principal, questionId, request));
    }
}
