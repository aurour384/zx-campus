package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.ProgressConfirmRequest;
import com.zxcampus.teaching.dto.SessionRecordCorrectionRequest;
import com.zxcampus.teaching.dto.SessionRecordRequest;
import com.zxcampus.teaching.dto.SessionRecordView;
import com.zxcampus.teaching.dto.SessionStudentView;
import com.zxcampus.teaching.dto.StudentProgressView;
import com.zxcampus.teaching.service.TeachingSessionService;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teaching")
public class TeachingSessionController {

    private final TeachingSessionService service;

    public TeachingSessionController(TeachingSessionService service) {
        this.service = service;
    }

    @PostMapping("/sessions/{sessionId}/records")
    public ResponseEntity<SessionRecordView> record(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String sessionId,
            @Valid @RequestBody SessionRecordRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.record(principal, sessionId, request));
    }

    @PostMapping("/session-records/{recordId}/corrections")
    public SessionRecordView correct(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String recordId,
            @Valid @RequestBody SessionRecordCorrectionRequest request) {
        return service.correct(principal, recordId, request);
    }

    @GetMapping("/sessions/{sessionId}/records")
    public List<SessionRecordView> listBySession(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String sessionId) {
        return service.listBySession(principal, sessionId);
    }

    @GetMapping("/session-records/{recordId}/students")
    public List<SessionStudentView> listStudents(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String recordId) {
        return service.listStudents(principal, recordId);
    }

    @PostMapping("/session-records/{recordId}/students/{studentId}/completion")
    public SessionStudentView confirmStudent(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String recordId,
            @PathVariable String studentId) {
        return service.confirmSessionStudent(principal, recordId, studentId);
    }

    @PostMapping("/progress/students/{studentId}/learned")
    public StudentProgressView confirmProgress(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String studentId,
            @Valid @RequestBody ProgressConfirmRequest request) {
        return service.confirmProgress(principal, studentId, request);
    }

    @GetMapping("/progress/me")
    public StudentProgressView myProgress(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.myProgress(principal);
    }

    @GetMapping("/progress/students/{studentId}")
    public StudentProgressView progressOf(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String studentId) {
        return service.progressOf(principal, studentId);
    }
}
