package com.zxcampus.academic.controller;

import com.zxcampus.academic.dto.AccountBindingRequest;
import com.zxcampus.academic.dto.ClassAssignmentRequest;
import com.zxcampus.academic.dto.ClassRequest;
import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.dto.StudentRequest;
import com.zxcampus.academic.dto.StudentView;
import com.zxcampus.academic.dto.TeacherHandoverRequest;
import com.zxcampus.academic.dto.TeacherHandoverView;
import com.zxcampus.academic.dto.TeacherRequest;
import com.zxcampus.academic.dto.TeacherView;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.academic.service.AcademicHandoverService;
import com.zxcampus.academic.service.AcademicScopeService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/academic")
public class AcademicDirectoryController {

    private final AcademicDirectoryService service;
    private final AcademicScopeService scopeService;
    private final AcademicHandoverService handoverService;

    public AcademicDirectoryController(AcademicDirectoryService service, AcademicScopeService scopeService,
            AcademicHandoverService handoverService) {
        this.service = service;
        this.scopeService = scopeService;
        this.handoverService = handoverService;
    }

    @GetMapping("/teachers")
    public List<TeacherView> listTeachers() {
        return service.listTeachers();
    }

    @PostMapping("/teachers")
    public ResponseEntity<TeacherView> createTeacher(@Valid @RequestBody TeacherRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createTeacher(request));
    }

    @PutMapping("/teachers/{teacherId}/account")
    public TeacherView bindTeacherAccount(
            @PathVariable String teacherId, @Valid @RequestBody AccountBindingRequest request) {
        return service.bindTeacherAccount(teacherId, request);
    }

    /** 甲01：交接清单预览（当前职责与保留原值的历史证据）。 */
    @GetMapping("/teachers/{teacherId}/handover-preview")
    public TeacherHandoverView handoverPreview(@PathVariable String teacherId) {
        return handoverService.preview(teacherId);
    }

    /** 甲01 / 甲02：执行教师交接，仅转移当前职责与待批事项，不改旧授课人与旧审核人。 */
    @PostMapping("/teachers/{teacherId}/handover")
    public TeacherHandoverView handover(
            @PathVariable String teacherId, @Valid @RequestBody TeacherHandoverRequest request) {
        return handoverService.handover(teacherId, request);
    }

    @GetMapping("/classes")
    public List<ClassView> listClasses(@AuthenticationPrincipal PlatformUserPrincipal principal) {
        return scopeService.listVisibleClasses(principal);
    }

    @PostMapping("/classes")
    public ResponseEntity<ClassView> createClass(@Valid @RequestBody ClassRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createClass(request));
    }

    @GetMapping("/classes/{classId}/roster")
    public RosterView getRoster(
            @PathVariable String classId, @AuthenticationPrincipal PlatformUserPrincipal principal) {
        return scopeService.getScopedRoster(principal, classId);
    }

    @GetMapping("/students")
    public List<StudentView> listStudents() {
        return service.listStudents();
    }

    @GetMapping("/students/unassigned")
    public List<StudentView> listUnassignedStudents() {
        return service.listUnassignedStudents();
    }

    @PostMapping("/students")
    public ResponseEntity<StudentView> createStudent(@Valid @RequestBody StudentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createStudent(request));
    }

    @PostMapping("/students/{studentId}/class")
    public StudentView assignStudentClass(
            @PathVariable String studentId, @Valid @RequestBody ClassAssignmentRequest request) {
        return service.assignStudentClass(studentId, request);
    }
}
