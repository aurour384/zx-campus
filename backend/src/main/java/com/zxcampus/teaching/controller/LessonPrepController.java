package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.LessonMaterialRequest;
import com.zxcampus.teaching.dto.LessonPrepCreateRequest;
import com.zxcampus.teaching.dto.LessonPrepView;
import com.zxcampus.teaching.service.LessonPrepService;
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

/**
 * 甲06：备课与资料确认（T03 老师端、A11 管理者查询）。读接口管理员可看全部班级。
 */
@RestController
@RequestMapping("/api/v1/teaching")
public class LessonPrepController {

    private final LessonPrepService service;

    public LessonPrepController(LessonPrepService service) {
        this.service = service;
    }

    @GetMapping("/lesson-preps")
    public LessonPrepView get(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam String classId) {
        return service.get(principal, classId);
    }

    @PostMapping("/lesson-preps")
    public ResponseEntity<LessonPrepView> save(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody LessonPrepCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.save(principal, request));
    }

    @PostMapping("/lesson-preps/{prepId}/materials")
    public LessonPrepView upload(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String prepId,
            @Valid @RequestBody LessonMaterialRequest request) {
        return service.upload(principal, prepId, request);
    }

    @PostMapping("/lesson-preps/{prepId}/submit")
    public LessonPrepView submit(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String prepId) {
        return service.submit(principal, prepId);
    }

    @PostMapping("/lesson-preps/{prepId}/confirm")
    public LessonPrepView confirm(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String prepId) {
        return service.confirm(principal, prepId);
    }

    @GetMapping("/lesson-preps/{prepId}/reviews")
    public List<LessonPrepView.ReviewView> reviews(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String prepId) {
        return service.reviews(principal, prepId);
    }
}
