package com.zxcampus.academic.controller;

import com.zxcampus.academic.dto.SessionRequest;
import com.zxcampus.academic.dto.SessionRescheduleRequest;
import com.zxcampus.academic.dto.SessionView;
import com.zxcampus.academic.dto.RescheduleRecordView;
import com.zxcampus.academic.dto.TeacherAssignmentRequest;
import com.zxcampus.academic.dto.TeacherAssignmentView;
import com.zxcampus.academic.dto.TrainingPlanRequest;
import com.zxcampus.academic.dto.TrainingPlanView;
import com.zxcampus.academic.service.AcademicScheduleService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
@RequestMapping("/api/v1/academic")
public class AcademicScheduleController {

    private final AcademicScheduleService service;

    public AcademicScheduleController(AcademicScheduleService service) {
        this.service = service;
    }

    @GetMapping("/training-plans")
    public List<TrainingPlanView> listTrainingPlans(@RequestParam(required = false) String classId) {
        return service.listTrainingPlans(classId);
    }

    @PostMapping("/training-plans")
    public ResponseEntity<TrainingPlanView> createTrainingPlan(@Valid @RequestBody TrainingPlanRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createTrainingPlan(request));
    }

    @GetMapping("/training-plans/{trainingPlanId}/assignments")
    public List<TeacherAssignmentView> listAssignments(@PathVariable String trainingPlanId) {
        return service.listAssignments(trainingPlanId);
    }

    @PostMapping("/training-plans/{trainingPlanId}/assignments")
    public ResponseEntity<TeacherAssignmentView> assignTeacher(
            @PathVariable String trainingPlanId, @Valid @RequestBody AssignmentBody body) {
        TeacherAssignmentRequest request = new TeacherAssignmentRequest(
                trainingPlanId, body.outlineItemId(), body.teacherId());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.assignTeacher(request));
    }

    @GetMapping("/sessions")
    public List<SessionView> listSessions(@RequestParam(required = false) String classId) {
        return service.listSessions(classId);
    }

    @PostMapping("/sessions")
    public ResponseEntity<SessionView> createSession(@Valid @RequestBody SessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createSession(request));
    }

    @PostMapping("/sessions/{sessionId}/reschedule")
    public SessionView rescheduleSession(
            @PathVariable String sessionId,
            @Valid @RequestBody SessionRescheduleRequest request,
            @AuthenticationPrincipal PlatformUserPrincipal principal) {
        return service.rescheduleSession(sessionId, request, principal == null ? "" : principal.getUsername());
    }

    @GetMapping("/sessions/{sessionId}/reschedules")
    public List<RescheduleRecordView> listSessionReschedules(@PathVariable String sessionId) {
        return service.listSessionReschedules(sessionId);
    }

    @PostMapping("/sessions/{sessionId}/cancel")
    public SessionView cancelSession(@PathVariable String sessionId) {
        return service.cancelSession(sessionId);
    }

    public record AssignmentBody(
            @jakarta.validation.constraints.NotBlank(message = "outlineItemId 不能为空") String outlineItemId,
            @jakarta.validation.constraints.NotBlank(message = "teacherId 不能为空") String teacherId) {
    }
}
