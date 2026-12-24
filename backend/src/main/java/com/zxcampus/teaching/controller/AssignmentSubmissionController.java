package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.MyAssignmentView;
import com.zxcampus.teaching.dto.PendingSubmissionView;
import com.zxcampus.teaching.dto.SubmissionReceiptView;
import com.zxcampus.teaching.dto.SubmissionRequest;
import com.zxcampus.teaching.dto.SubmissionView;
import com.zxcampus.teaching.service.AssignmentSubmissionService;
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
@RequestMapping("/api/v1/teaching")
public class AssignmentSubmissionController {

    private final AssignmentSubmissionService service;

    public AssignmentSubmissionController(AssignmentSubmissionService service) {
        this.service = service;
    }

    @GetMapping("/assignments/mine")
    public List<MyAssignmentView> myAssignments(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.myAssignments(principal);
    }

    @PostMapping("/assignment-batches/{batchId}/submissions")
    public ResponseEntity<SubmissionReceiptView> submit(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String batchId,
            @Valid @RequestBody SubmissionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.submit(principal, batchId, request));
    }

    @GetMapping("/assignment-batches/{batchId}/submissions")
    public List<PendingSubmissionView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String batchId,
            @RequestParam(required = false) String status) {
        return service.listForTeacher(principal, batchId, status);
    }

    @GetMapping("/assignment-batches/{batchId}/submissions/{submissionId}")
    public SubmissionView detail(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String batchId,
            @PathVariable String submissionId) {
        return service.detail(principal, batchId, submissionId);
    }
}
