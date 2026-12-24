package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.BatchCreateRequest;
import com.zxcampus.teaching.dto.BatchPatchRequest;
import com.zxcampus.teaching.dto.BatchSummaryView;
import com.zxcampus.teaching.dto.BatchView;
import com.zxcampus.teaching.dto.PublishView;
import com.zxcampus.teaching.service.AssignmentBatchService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/teaching")
public class AssignmentBatchController {

    private final AssignmentBatchService service;

    public AssignmentBatchController(AssignmentBatchService service) {
        this.service = service;
    }

    @PostMapping("/assignment-batches")
    public ResponseEntity<BatchView> create(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody BatchCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(principal, request));
    }

    @PostMapping("/assignment-batches/{batchId}/publish")
    public PublishView publish(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String batchId) {
        return service.publish(principal, batchId);
    }

    @PatchMapping("/assignment-batches/{batchId}")
    public BatchView patch(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String batchId,
            @Valid @RequestBody BatchPatchRequest request) {
        return service.patch(principal, batchId, request);
    }

    @GetMapping("/assignment-batches")
    public List<BatchSummaryView> list(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @RequestParam(required = false) String classId,
            @RequestParam(required = false) String status) {
        return service.list(principal, classId, status);
    }

    @GetMapping("/assignment-batches/{batchId}")
    public BatchView detail(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String batchId) {
        return service.detail(principal, batchId);
    }
}
