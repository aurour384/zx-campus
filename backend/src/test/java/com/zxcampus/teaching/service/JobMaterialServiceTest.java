package com.zxcampus.teaching.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.LearningAssistResultView;
import com.zxcampus.insight.service.LearningAssistanceService;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.dto.JobMatchRequest;
import com.zxcampus.teaching.dto.JobMaterialRequest;
import com.zxcampus.teaching.entity.AssignmentBatchEntity;
import com.zxcampus.teaching.entity.CourseStudentProgressEntity;
import com.zxcampus.teaching.entity.JobMaterialEntity;
import com.zxcampus.teaching.entity.JobPositionEntity;
import com.zxcampus.teaching.entity.SubmissionEntity;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import com.zxcampus.teaching.mapper.AssignmentBatchMapper;
import com.zxcampus.teaching.mapper.CourseStudentProgressMapper;
import com.zxcampus.teaching.mapper.JobMaterialMapper;
import com.zxcampus.teaching.mapper.SubmissionMapper;
import com.zxcampus.teaching.support.TeachingAccess;
import com.zxcampus.teaching.support.TeachingEntityMetadata;
import java.time.LocalDateTime;
import java.util.List;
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
class JobMaterialServiceTest {

    @Mock
    private JobMaterialMapper materialMapper;
    @Mock
    private CourseStudentProgressMapper progressMapper;
    @Mock
    private SubmissionMapper submissionMapper;
    @Mock
    private AssignmentBatchMapper batchMapper;
    @Mock
    private AcademicLookupMapper academicLookup;
    @Mock
    private JobPositionService positionService;
    @Mock
    private LearningAssistanceService learningAssistanceService;
    @Mock
    private TeachingAccess access;

    private JobMaterialService service;

    private final PlatformUserPrincipal student = new PlatformUserPrincipal(
            3001L, "student", "hash", "陈思宁", "ACTIVE", List.of("STUDENT"));

    @BeforeEach
    void setUp() {
        TeachingEntityMetadata.init(JobMaterialEntity.class);
        service = new JobMaterialService(materialMapper, progressMapper, submissionMapper, batchMapper,
                academicLookup, positionService, learningAssistanceService, access);
        when(access.requireStudent(any())).thenReturn(new TeachingAccess.StudentIdentity(3001L, 1001L));
        when(academicLookup.findCourseVersionName(4001L)).thenReturn("Web 开发");
        when(materialMapper.insert(any(JobMaterialEntity.class))).thenAnswer(invocation -> {
            JobMaterialEntity entity = invocation.getArgument(0);
            entity.setId(8001L);
            return 1;
        });
    }

    @Test
    void catalogOnlyListsOwnLearnedCourseAndOwnSubmittedWorks() {
        CourseStudentProgressEntity progress = new CourseStudentProgressEntity();
        progress.setStudentId(3001L);
        progress.setCourseVersionId(4001L);
        progress.setLearnedFlag(true);
        progress.setLearnedAt(LocalDateTime.now());
        when(progressMapper.selectList(any())).thenReturn(List.of(progress));

        SubmissionEntity submission = new SubmissionEntity();
        submission.setId(9001L);
        submission.setBatchId(700L);
        submission.setStudentId(3001L);
        submission.setVersionNo(2);
        submission.setStatus("PASSED");
        submission.setSubmittedAt(LocalDateTime.now());
        when(submissionMapper.selectList(any())).thenReturn(List.of(submission));
        AssignmentBatchEntity batch = new AssignmentBatchEntity();
        batch.setId(700L);
        batch.setTitle("需求文档作业");
        when(batchMapper.selectById(700L)).thenReturn(batch);

        var candidates = service.catalog(student);

        assertThat(candidates).hasSize(2);
        assertThat(candidates.get(0).materialType()).isEqualTo("COURSE_PROGRESS");
        assertThat(candidates.get(0).label()).isEqualTo("课程已学：Web 开发");
        assertThat(candidates.get(1).materialType()).isEqualTo("SUBMISSION");
        assertThat(candidates.get(1).label()).isEqualTo("需求文档作业 · V2");
    }

    @Test
    void cannotSelectCourseProgressThatIsNotLearnedYet() {
        when(progressMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.select(student, new JobMaterialRequest("COURSE_PROGRESS", "4001")))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("MATERIAL_NOT_OWNED");
                });
        verify(materialMapper, never()).insert(any(JobMaterialEntity.class));
    }

    @Test
    void selectingOwnSubmissionStoresSnapshotLabel() {
        SubmissionEntity submission = new SubmissionEntity();
        submission.setId(9001L);
        submission.setBatchId(700L);
        submission.setStudentId(3001L);
        submission.setVersionNo(1);
        submission.setStatus("SUBMITTED");
        submission.setSubmittedAt(LocalDateTime.now());
        when(submissionMapper.selectById(9001L)).thenReturn(submission);
        AssignmentBatchEntity batch = new AssignmentBatchEntity();
        batch.setId(700L);
        batch.setTitle("需求文档作业");
        when(batchMapper.selectById(700L)).thenReturn(batch);
        when(materialMapper.selectOne(any())).thenReturn(null);

        var view = service.select(student, new JobMaterialRequest("SUBMISSION", "9001"));

        assertThat(view.materialId()).isEqualTo("8001");
        assertThat(view.label()).isEqualTo("需求文档作业 · V1");
        ArgumentCaptor<JobMaterialEntity> captor = ArgumentCaptor.forClass(JobMaterialEntity.class);
        verify(materialMapper).insert(captor.capture());
        assertThat(captor.getValue().getStudentId()).isEqualTo(3001L);
    }

    @Test
    void cannotRemoveSomeoneElsesMaterial() {
        JobMaterialEntity material = new JobMaterialEntity();
        material.setId(8001L);
        material.setStudentId(3002L);
        when(materialMapper.selectById(8001L)).thenReturn(material);

        assertThatThrownBy(() -> service.remove(student, "8001"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getCode()).isEqualTo("NOT_MATERIAL_OWNER");
                });
        verify(materialMapper, never()).updateById(any(JobMaterialEntity.class));
    }

    @Test
    void matchWithoutPositionAndRequirementAsksForSupplement() {
        when(materialMapper.selectById(8001L)).thenReturn(material());

        assertThatThrownBy(() -> service.match(student, new JobMatchRequest(null, null, List.of("8001"))))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("JOB_REQUIREMENT_MISSING");
                });
        verify(learningAssistanceService, never()).jobMatch(any());
    }

    @Test
    void matchWithPlatformPositionReturnsBasisAndGapsFromInsightService() {
        when(materialMapper.selectById(8001L)).thenReturn(material());
        JobPositionEntity position = new JobPositionEntity();
        position.setId(5L);
        position.setTitle("Java 后端开发实习生");
        position.setSource("校园招聘平台");
        position.setStatus("ENABLED");
        when(positionService.requireEnabled("5")).thenReturn(position);
        when(positionService.findById("5")).thenReturn(java.util.Optional.of(position));
        when(learningAssistanceService.jobMatch(any())).thenReturn(new LearningAssistResultView(
                1L, "JOB_MATCH", "5", "Java、Spring Boot、MySQL",
                List.of("需求文档作业 · V1"), "（模拟）匹配结果", "仅使用本次选定材料",
                "缺少可量化的项目经历", true, LocalDateTime.now()));

        var view = service.match(student, new JobMatchRequest("5", null, List.of("8001")));

        assertThat(view.positionTitle()).isEqualTo("Java 后端开发实习生");
        assertThat(view.positionSource()).isEqualTo("校园招聘平台");
        assertThat(view.materials()).containsExactly("需求文档作业 · V1");
        assertThat(view.evidenceGaps()).contains("缺少可量化");
        assertThat(view.simulated()).isTrue();
    }

    private JobMaterialEntity material() {
        JobMaterialEntity entity = new JobMaterialEntity();
        entity.setId(8001L);
        entity.setStudentId(3001L);
        entity.setMaterialType("SUBMISSION");
        entity.setRefId("9001");
        entity.setLabel("需求文档作业 · V1");
        entity.setCreatedAt(LocalDateTime.now());
        return entity;
    }
}
