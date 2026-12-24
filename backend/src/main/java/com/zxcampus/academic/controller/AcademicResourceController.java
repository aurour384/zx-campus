package com.zxcampus.academic.controller;

import com.zxcampus.academic.dto.AcademicResourceRequests.AddVersionRequest;
import com.zxcampus.academic.dto.AcademicResourceRequests.CreateResourceRequest;
import com.zxcampus.academic.dto.AcademicResourceRequests.DeliverRequest;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceDeliveryView;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceVersionView;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceView;
import com.zxcampus.academic.service.AcademicResourceService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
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
@RequestMapping("/api/v1/academic/resources")
public class AcademicResourceController {

    private final AcademicResourceService service;

    public AcademicResourceController(AcademicResourceService service) {
        this.service = service;
    }

    @GetMapping
    public List<ResourceView> listResources() {
        return service.listResources();
    }

    @PostMapping
    public ResponseEntity<ResourceView> createResource(@Valid @RequestBody CreateResourceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createResource(request));
    }

    @GetMapping("/{resourceId}/versions")
    public List<ResourceVersionView> listVersions(@PathVariable String resourceId) {
        return service.listVersions(resourceId);
    }

    @PostMapping("/{resourceId}/versions")
    public ResponseEntity<ResourceVersionView> addVersion(
            @PathVariable String resourceId, @Valid @RequestBody AddVersionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addVersion(resourceId, request));
    }

    @PostMapping("/deliveries")
    public ResponseEntity<ResourceDeliveryView> deliver(
            @AuthenticationPrincipal PlatformUserPrincipal principal,
            @Valid @RequestBody DeliverRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.deliver(principal, request));
    }

    @GetMapping("/deliveries")
    public List<ResourceDeliveryView> listDeliveries(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.listDeliveries(principal);
    }

    @GetMapping("/deliveries/{deliveryId}")
    public ResourceDeliveryView getDelivery(
            @AuthenticationPrincipal PlatformUserPrincipal principal, @PathVariable String deliveryId) {
        return service.getDelivery(principal, deliveryId);
    }
}
