package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.LearningAssistRequest;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.service.LearningAssistanceService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.LearningAssistAskRequest;
import com.zxcampus.teaching.dto.LearningAssistRecordView;
import com.zxcampus.teaching.entity.JobMaterialEntity;
import com.zxcampus.teaching.support.TeachingAccess;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TeachingLearningAssistServiceTest {

    @Mock
    private JobMaterialService jobMaterialService;

    @Mock
    private JobPositionService jobPositionService;

    @Mock
    private LearningAssistanceService learningAssistanceService;

    @Mock
    private TeachingAccess access;

    private TeachingLearningAssistService service;

    private final PlatformUserPrincipal student = new PlatformUserPrincipal(
            3001L, "student", "hash", "陈思宁", "ACTIVE", List.of("STUDENT"));

    @BeforeEach
    void setUp() {
        service = new TeachingLearningAssistService(
                jobMaterialService, jobPositionService, learningAssistanceService, access);
        when(access.requireStudent(student))
                .thenReturn(new TeachingAccess.StudentIdentity(3001L, 1001L));
        when(jobMaterialService.requireSelectedMaterials(eq(3001L), any()))
                .thenReturn(List.of(material("课程已学：Web 开发")));
        when(jobPositionService.findById(any())).thenReturn(Optional.empty());
    }

    @Test
    void qaUsesOnlySelectedMaterialsAndKeepsSimulatedFlag() {
        when(learningAssistanceService.qa(any())).thenReturn(result(
                1L, "QA", null, null, "（模拟）组件通信可用 props 与事件"));

        LearningAssistRecordView view = service.qa(student, new LearningAssistAskRequest(
                List.of("8001"), "组件之间如何传递状态？", null, null));

        ArgumentCaptor<LearningAssistRequest> captor = ArgumentCaptor.forClass(LearningAssistRequest.class);
        verify(learningAssistanceService).qa(captor.capture());
        LearningAssistRequest request = captor.getValue();
        assertThat(request.studentId()).isEqualTo("3001");
        assertThat(request.viewerId()).isEqualTo("3001");
        assertThat(request.selectedMaterials()).containsExactly("课程已学：Web 开发");
        assertThat(request.inputText()).isEqualTo("组件之间如何传递状态？");
        assertThat(view.serviceType()).isEqualTo("QA");
        assertThat(view.simulated()).isTrue();
        assertThat(view.evidenceGaps()).contains("不会写成事实");
    }

    @Test
    void interviewRequiresPositionOrRequirement() {
        assertThatThrownBy(() -> service.interview(student, new LearningAssistAskRequest(
                List.of("8001"), null, null, "   ")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("JOB_REQUIREMENT_MISSING");
                });
        verify(learningAssistanceService, never()).interview(any());
    }

    @Test
    void qaRejectsBlankQuestion() {
        assertThatThrownBy(() -> service.qa(student, new LearningAssistAskRequest(
                List.of("8001"), "  ", null, null)))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("VALIDATION_ERROR");
                });
        verify(learningAssistanceService, never()).qa(any());
    }

    @Test
    void recordsOnlyReturnTheThreeAssistedServicesForCurrentStudent() {
        when(learningAssistanceService.listRecords("3001", "3001")).thenReturn(List.of(
                result(1L, "QA", null, null, "答疑结果"),
                result(2L, "JOB_MATCH", null, null, "岗位匹配结果"),
                result(3L, "RESUME", null, null, "简历辅助结果")));

        List<LearningAssistRecordView> records = service.records(student, null);

        assertThat(records).extracting(LearningAssistRecordView::serviceType)
                .containsExactly("QA", "RESUME");
    }

    private static JobMaterialEntity material(String label) {
        JobMaterialEntity entity = new JobMaterialEntity();
        entity.setId(8001L);
        entity.setLabel(label);
        return entity;
    }

    private static LearningAssistResultView result(
            Long id, String serviceType, String positionRef, String jobRequirement, String text) {
        return new LearningAssistResultView(
                id, serviceType, positionRef, jobRequirement, List.of("课程已学：Web 开发"),
                text, "仅使用本次选定材料：课程已学：Web 开发",
                "（模拟）未在所选材料中找到佐证的经历不会写成事实",
                true, LocalDateTime.of(2026, 12, 26, 2, 0));
    }
}
