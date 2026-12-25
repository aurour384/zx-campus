package com.zxcampus.teaching.controller;

import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.JobMatchRequest;
import com.zxcampus.teaching.dto.JobMatchView;
import com.zxcampus.teaching.dto.JobMaterialCandidateView;
import com.zxcampus.teaching.dto.JobMaterialRequest;
import com.zxcampus.teaching.dto.JobMaterialView;
import com.zxcampus.teaching.dto.JobPositionRequest;
import com.zxcampus.teaching.dto.JobPositionView;
import com.zxcampus.teaching.service.JobMaterialService;
import com.zxcampus.teaching.service.JobPositionService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 乙07 · A13/S09：平台招聘岗位维护、本人材料选择与岗位匹配结果页。 */
@RestController
@RequestMapping("/api/v1/teaching")
public class JobAssistanceController {

    private final JobPositionService positionService;
    private final JobMaterialService materialService;

    public JobAssistanceController(JobPositionService positionService, JobMaterialService materialService) {
        this.positionService = positionService;
        this.materialService = materialService;
    }

    @GetMapping("/job-positions")
    public List<JobPositionView> listPositions(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return positionService.list(principal);
    }

    @PostMapping("/job-positions")
    public ResponseEntity<JobPositionView> createPosition(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody JobPositionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(positionService.create(principal, request));
    }

    @PatchMapping("/job-positions/{positionId}")
    public JobPositionView updatePosition(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String positionId,
            @Valid @RequestBody JobPositionRequest request) {
        return positionService.update(principal, positionId, request);
    }

    @GetMapping("/job-materials/catalog")
    public List<JobMaterialCandidateView> catalog(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return materialService.catalog(principal);
    }

    @GetMapping("/job-materials/mine")
    public List<JobMaterialView> myMaterials(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return materialService.myMaterials(principal);
    }

    @PostMapping("/job-materials")
    public ResponseEntity<JobMaterialView> selectMaterial(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody JobMaterialRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(materialService.select(principal, request));
    }

    @DeleteMapping("/job-materials/{materialId}")
    public ResponseEntity<Void> removeMaterial(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @PathVariable String materialId) {
        materialService.remove(principal, materialId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/job-materials/match")
    public ResponseEntity<JobMatchView> match(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody JobMatchRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(materialService.match(principal, request));
    }

    @GetMapping("/job-materials/matches")
    public List<JobMatchView> matches(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return materialService.myMatches(principal);
    }
}
