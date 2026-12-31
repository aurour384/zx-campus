package com.zxcampus.insight.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.adapter.SampleBatchRecordAdapter;
import com.zxcampus.insight.dto.CreateAiWorkflowRequest;
import com.zxcampus.insight.dto.CreateRecordingEvaluationRequest;
import com.zxcampus.insight.dto.CreateTeachingIssueRequest;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.ReviewTeachingIssueRequest;
import com.zxcampus.insight.dto.SubmitTeachingEvidenceRequest;
import com.zxcampus.insight.dto.TeachingEvidenceView;
import com.zxcampus.insight.dto.TeachingIssueView;
import com.zxcampus.insight.port.TeachingIssueStatus;
import com.zxcampus.insight.service.AiInvocationService;
import com.zxcampus.insight.service.AiSkillService;
import com.zxcampus.insight.service.AiTaskService;
import com.zxcampus.insight.service.AiWorkflowService;
import com.zxcampus.insight.service.LearningAssistanceService;
import com.zxcampus.insight.service.RecordingEvaluationService;
import com.zxcampus.insight.service.TeachingSupervisionService;
import com.zxcampus.platform.mapper.PlatformScopeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.teaching.support.TeachingAccess;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class InsightControllerAccessTest {

    private final PlatformAccessService access = new PlatformAccessService(mock(PlatformScopeMapper.class));

    private static PlatformUserPrincipal principal(long id, String role) {
        return new PlatformUserPrincipal(id, "u" + id, "x", "用户" + id, "ACTIVE", List.of(role));
    }

    private final PlatformUserPrincipal admin = principal(1L, "ADMIN");
    private final PlatformUserPrincipal teacher = principal(2001L, "TEACHER");
    private final PlatformUserPrincipal student = principal(3001L, "STUDENT");

    private static TeachingIssueView issue(String teacherId) {
        return new TeachingIssueView(1L, "CLASS", "1003", "问题", null, "LESSON_PREP", "ref", teacherId,
                "要求", "ASSIGNED", "1", null, null, null, null, null, LocalDateTime.now(), LocalDateTime.now(),
                List.<TeachingEvidenceView>of());
    }

    private static void assertForbidden(Runnable action) {
        assertThatThrownBy(action::run)
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void aiInvocationIsAdminOnly() {
        AiInvocationService service = mock(AiInvocationService.class);
        AiInvocationController controller = new AiInvocationController(service, access);

        assertForbidden(() -> controller.list(teacher, null, null, null));
        assertForbidden(() -> controller.detail(student, 1L));
        assertForbidden(() -> controller.retry(teacher, 1L));
        verify(service, never()).list(any(), any(), any());
        when(service.list(null, null, null)).thenReturn(List.of());
        assertThat(controller.list(admin, null, null, null)).isEmpty();
    }

    @Test
    void aiSkillAiWorkflowAndRecordingAreAdminOnly() {
        AiSkillService skillService = mock(AiSkillService.class);
        AiWorkflowService workflowService = mock(AiWorkflowService.class);
        RecordingEvaluationService recordingService = mock(RecordingEvaluationService.class);
        AiTaskService taskService = mock(AiTaskService.class);

        AiSkillController skillController = new AiSkillController(skillService, access);
        AiWorkflowController workflowController = new AiWorkflowController(workflowService, access);
        RecordingEvaluationController recordingController =
                new RecordingEvaluationController(recordingService, access);
        AiTaskController taskController = new AiTaskController(taskService, access);

        assertForbidden(() -> skillController.list(teacher));
        assertForbidden(() -> skillController.create(student,
                new com.zxcampus.insight.dto.CreateAiSkillRequest("a", "b", "c", "d", "e", null, null)));
        assertForbidden(() -> workflowController.list(student));
        assertForbidden(() -> workflowController.create(teacher,
                new CreateAiWorkflowRequest("WF", "编排", "用途", null)));
        assertForbidden(() -> recordingController.create(student,
                new CreateRecordingEvaluationRequest("999", null, null, null, null, "3001")));
        assertForbidden(() -> recordingController.list(teacher, null));
        assertForbidden(() -> taskController.detail(student, 1L));

        verify(skillService, never()).listSkills();
        verify(workflowService, never()).list();
        verify(recordingService, never()).create(any());
        verify(taskService, never()).task(any(Long.class));
        when(skillService.listSkills()).thenReturn(List.of());
        assertThat(skillController.list(admin)).isEmpty();
    }

    @Test
    void supervisionSeparatesAdminAndTeacherResponsibilities() {
        TeachingSupervisionService service = mock(TeachingSupervisionService.class);
        TeachingAccess teachingAccess = mock(TeachingAccess.class);
        TeachingSupervisionController controller =
                new TeachingSupervisionController(service, access, teachingAccess);

        when(teachingAccess.requireTeacher(teacher)).thenReturn(2001L);
        when(service.list(eq("CLASS"), eq("1003"), eq("2001"), isNull())).thenReturn(List.of(issue("2001")));
        when(service.detail(1L)).thenReturn(issue("2001"));
        when(service.detail(2L)).thenReturn(issue("2002"));

        // 教师只能看到/处理指派给本人的问题，且不能代管他人问题。
        assertThat(controller.list(teacher, "CLASS", "1003", null, null)).hasSize(1);
        assertForbidden(() -> controller.list(teacher, null, null, "2002", null));
        assertForbidden(() -> controller.detail(teacher, 2L));
        assertForbidden(() -> controller.submitEvidence(teacher, 2L,
                new SubmitTeachingEvidenceRequest("TUTORING_NOTE", "ref", null, "2001")));
        assertThat(controller.detail(teacher, 1L).teacherId()).isEqualTo("2001");

        // 学生完全不可读；指派与复核仅管理员可做。
        assertForbidden(() -> controller.list(student, null, null, null, null));
        assertForbidden(() -> controller.detail(student, 1L));
        assertForbidden(() -> controller.review(teacher, 1L,
                new ReviewTeachingIssueRequest("2001", "CLOSE", "ok")));
        assertForbidden(() -> controller.create(teacher, new CreateTeachingIssueRequest(
                "CLASS", "1003", "标题", null, "LESSON_PREP", "ref", "2001", "要求", "2001")));
        verify(service, never()).create(any());
        verify(service, never()).review(any(Long.class), any());

        when(service.list(null, null, null, TeachingIssueStatus.ASSIGNED)).thenReturn(List.of(issue("2001")));
        assertThat(controller.list(admin, null, null, null, TeachingIssueStatus.ASSIGNED)).hasSize(1);
        assertThat(controller.detail(admin, 2L).teacherId()).isEqualTo("2002");
    }

    @Test
    void legacyLearningAssistanceUsesLoggedInStudentIdentity() {
        LearningAssistanceService service = mock(LearningAssistanceService.class);
        TeachingAccess teachingAccess = mock(TeachingAccess.class);
        LearningAssistanceController controller = new LearningAssistanceController(service, teachingAccess);
        PlatformUserPrincipal student2 = principal(3002L, "STUDENT");
        when(teachingAccess.requireStudent(student2)).thenReturn(new TeachingAccess.StudentIdentity(3002L, 1003L));
        when(teachingAccess.requireStudent(student)).thenReturn(new TeachingAccess.StudentIdentity(3001L, 1003L));
        when(teachingAccess.requireStudent(admin)).thenThrow(new ApiException(
                HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", "仅学生可执行该操作"));

        // 冒用他人 studentId/viewerId 一律 403。
        assertForbidden(() -> controller.listRecords(student2, "3001", "3001"));
        assertForbidden(() -> controller.detailRecord(student2, 1L, "3001"));
        assertForbidden(() -> controller.qa(student2, new LearningAssistRequest(
                "3001", "3001", null, null, List.of("材料"), "问题")));
        verify(service, never()).listRecords(any(), any());
        verify(service, never()).detailRecord(any(Long.class), any());
        verify(service, never()).qa(any());

        // 不传或传本人 id：使用登录身份读取本人记录。
        when(service.listRecords("3002", "3002")).thenReturn(List.of());
        assertThat(controller.listRecords(student2, null, null)).isEmpty();
        assertThat(controller.listRecords(student2, "3002", "3002")).isEmpty();
        assertForbidden(() -> controller.listRecords(admin, "3001", "3001"));
    }

    @Test
    void sampleBatchStatisticsRejectStudents() {
        SampleBatchRecordAdapter adapter = new SampleBatchRecordAdapter();
        assertThat(adapter.listBatches(admin)).hasSize(2);
        assertThat(adapter.listBatches(teacher)).hasSize(2);
        // 批次顺序固定：统计口径样例 6500 在前，零接收样例 6600 在后（页面默认选中第一项）
        assertThat(adapter.listBatches(admin))
                .extracting(summary -> summary.batchId())
                .containsExactly("6500", "6600");
        assertThat(adapter.findBatch(admin, "6500")).isPresent();
        assertForbidden(() -> adapter.listBatches(student));
        assertForbidden(() -> adapter.findBatch(student, "6500"));
    }
}
