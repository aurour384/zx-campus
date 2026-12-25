package com.zxcampus.academic.controller;

import com.zxcampus.academic.dto.CourseDraftRequest;
import com.zxcampus.academic.dto.CourseDraftView;
import com.zxcampus.academic.dto.CoursePublicationView;
import com.zxcampus.academic.dto.AcademicCourseCompareViews.CourseVersionCompareView;
import com.zxcampus.academic.dto.CourseVersionRequest;
import com.zxcampus.academic.dto.CourseVersionRevisionView;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.DraftReviewRequest;
import com.zxcampus.academic.dto.DraftReviewView;
import com.zxcampus.academic.dto.OutlineImportRequest;
import com.zxcampus.academic.dto.OutlineImportView;
import com.zxcampus.academic.dto.OutlineItemRequest;
import com.zxcampus.academic.dto.OutlineItemView;
import com.zxcampus.academic.service.AcademicCourseDraftService;
import com.zxcampus.academic.service.AcademicCourseService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/academic/course-versions")
public class AcademicCourseController {

    private final AcademicCourseService service;
    private final AcademicCourseDraftService draftService;

    public AcademicCourseController(AcademicCourseService service, AcademicCourseDraftService draftService) {
        this.service = service;
        this.draftService = draftService;
    }

    @GetMapping
    public List<CourseVersionView> listCourseVersions() {
        return service.listCourseVersions();
    }

    @PostMapping
    public ResponseEntity<CourseVersionView> createCourseVersion(@Valid @RequestBody CourseVersionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createCourseVersion(request));
    }

    /** 甲07：生成课程草案（全部课题 ai_reviewed=0，发布前须人工核对入稿）。 */
    @PostMapping("/drafts")
    public ResponseEntity<CourseDraftView> generateCourseDraft(@Valid @RequestBody CourseDraftRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(draftService.generateCourseDraft(request));
    }

    /** 甲07：人工核对草案课题，核对通过后才可随整稿发布。 */
    @PostMapping("/{courseVersionId}/draft-review")
    public DraftReviewView reviewDraft(
            @PathVariable String courseVersionId, @Valid @RequestBody DraftReviewRequest request) {
        return draftService.reviewDraft(courseVersionId, request);
    }

    @GetMapping("/{courseVersionId}/outline-items")
    public List<OutlineItemView> listOutlineItems(@PathVariable String courseVersionId) {
        return service.listOutlineItems(courseVersionId);
    }

    @PostMapping("/{courseVersionId}/outline-items")
    public ResponseEntity<OutlineItemView> addOutlineItem(
            @PathVariable String courseVersionId, @Valid @RequestBody OutlineItemRequest request) {
        OutlineItemRequest body = new OutlineItemRequest(
                courseVersionId, request.parentId(), request.level(), request.name(),
                request.coreTechnology(), request.standardHours(), request.sortOrder(), request.aiReviewed());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.addOutlineItem(body));
    }

    @PostMapping("/{courseVersionId}/outline-items/import")
    public ResponseEntity<OutlineImportView> importOutlineItems(
            @PathVariable String courseVersionId, @Valid @RequestBody OutlineImportRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.importOutlineItems(courseVersionId, request));
    }

    @GetMapping("/{courseVersionId}/outline-items/export")
    public List<OutlineItemView> exportOutlineItems(
            @PathVariable String courseVersionId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean aiReviewed) {
        return service.exportOutlineItems(courseVersionId, keyword, level, status, aiReviewed);
    }

    @PostMapping("/{courseVersionId}/publish")
    public CoursePublicationView publish(@PathVariable String courseVersionId) {
        return service.publishCourseVersion(courseVersionId);
    }

    @GetMapping("/{courseVersionId}/publication")
    public CoursePublicationView publication(@PathVariable String courseVersionId) {
        return service.getPublication(courseVersionId);
    }

    /** 甲03 换版：从已发布版本生成修订稿（DRAFT，编码 4001-v2），旧版本及其绑定的班级不受影响。 */
    @PostMapping("/{courseVersionId}/revisions")
    public ResponseEntity<CourseVersionRevisionView> revise(@PathVariable String courseVersionId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.reviseCourseVersion(courseVersionId));
    }

    /** 甲03 换版对比：以 ?with= 指定要对照的版本，按名称路径给出增删改、移动与课时差异。 */
    @GetMapping("/{courseVersionId}/compare")
    public CourseVersionCompareView compare(@PathVariable String courseVersionId,
            @RequestParam("with") String withVersionId) {
        return service.compareCourseVersions(courseVersionId, withVersionId);
    }
}
