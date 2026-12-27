package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.CourseDraftRequest;
import com.zxcampus.academic.dto.CourseDraftView;
import com.zxcampus.academic.dto.DraftReviewRequest;
import com.zxcampus.academic.dto.DraftReviewView;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.insight.dto.AiInvocationDetailView;
import com.zxcampus.insight.dto.AiInvocationView;
import com.zxcampus.insight.dto.AiWorkflowRunView;
import com.zxcampus.insight.dto.CreateAiInvocationRequest;
import com.zxcampus.insight.port.AiWorkflow;
import com.zxcampus.insight.port.AiWorkflowRepository;
import com.zxcampus.insight.port.AiWorkflowStatus;
import com.zxcampus.insight.service.AiInvocationService;
import com.zxcampus.insight.service.AiWorkflowService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class AcademicCourseDraftServiceTest {

    @Mock
    private CourseVersionMapper versionMapper;
    @Mock
    private CourseOutlineItemMapper itemMapper;
    @Mock
    private AiInvocationService aiInvocationService;
    @Mock
    private AiWorkflowService workflowService;
    @Mock
    private AiWorkflowRepository workflowRepository;

    private AcademicCourseDraftService service;

    @BeforeEach
    void setUp() {
        service = new AcademicCourseDraftService(versionMapper, itemMapper, aiInvocationService,
                workflowService, workflowRepository, new ObjectMapper());
        lenient().when(workflowRepository.findWorkflowByCode(any())).thenReturn(Optional.empty());
    }

    @Test
    void generateDraftCreatesUnreviewedOutlineWithAiTrace() {
        when(versionMapper.selectCount(any())).thenReturn(0L);
        when(versionMapper.insert(any(CourseVersionEntity.class))).thenReturn(1);
        when(itemMapper.insert(any(CourseOutlineItemEntity.class))).thenReturn(1);
        when(aiInvocationService.create(any(CreateAiInvocationRequest.class)))
                .thenReturn(invocationView("1", "9", true));

        CourseDraftView view = service.generateCourseDraft(new CourseDraftRequest(
                "9501-v1", "Web 全栈课程", "2001", null, List.of("需求分析", "前后端联调")));

        assertThat(view.versionCode()).isEqualTo("9501-v1");
        assertThat(view.invocationId()).isEqualTo("1");
        assertThat(view.taskId()).isEqualTo("9");
        assertThat(view.simulated()).isTrue();
        assertThat(view.unreviewedCount()).isEqualTo(7);
        assertThat(view.outlineItems()).allSatisfy(item -> assertThat(item.aiReviewed()).isFalse());
        assertThat(view.outlineItems()).filteredOn(item -> "LESSON".equals(item.level())).hasSize(2);

        ArgumentCaptor<CreateAiInvocationRequest> captor = ArgumentCaptor.forClass(CreateAiInvocationRequest.class);
        verify(aiInvocationService).create(captor.capture());
        assertThat(captor.getValue().bizType()).isEqualTo("COURSE_DRAFT");
        assertThat(captor.getValue().capabilityCode()).isEqualTo("COURSE_OUTLINE_DRAFT");
        assertThat(captor.getValue().bizId()).isEqualTo("9501-v1");
        assertThat(captor.getValue().resultTarget()).startsWith("academic_course_version/");
    }

    @Test
    void generateDraftUsesPublishedWorkflowItems() {
        when(versionMapper.selectCount(any())).thenReturn(0L);
        when(versionMapper.insert(any(CourseVersionEntity.class))).thenReturn(1);
        when(itemMapper.insert(any(CourseOutlineItemEntity.class))).thenReturn(1);
        when(aiInvocationService.create(any(CreateAiInvocationRequest.class)))
                .thenReturn(invocationView("2", "10", false));
        AiWorkflow workflow = publishedWorkflow();
        when(workflowRepository.findWorkflowByCode("COURSE_DRAFT")).thenReturn(Optional.of(workflow));
        String outline = "```json\n{\"items\":["
                + "{\"level\":\"STAGE\",\"name\":\"Web 全栈\",\"parentIndex\":-1,\"sortOrder\":0},"
                + "{\"level\":\"TOPIC\",\"name\":\"需求分析\",\"parentIndex\":0,\"sortOrder\":1},"
                + "{\"level\":\"CHAPTER\",\"name\":\"需求分析·基础章节\",\"parentIndex\":1,\"sortOrder\":2},"
                + "{\"level\":\"LESSON\",\"name\":\"需求分析·课题草案\",\"parentIndex\":2,\"sortOrder\":3}]}\n```";
        when(workflowService.invoke(any(Long.class), any()))
                .thenReturn(new AiWorkflowRunView(7L, "COURSE_DRAFT", true,
                        List.of(new AiWorkflowRunView.StepRun(1, "COURSE_OUTLINE_DRAFT", "v1",
                                "academic_course_outline_item", true, outline, null, null, false))));

        CourseDraftView view = service.generateCourseDraft(new CourseDraftRequest(
                "9502-v1", "Web 全栈课程", "2001", "v1", List.of("需求分析")));

        assertThat(view.outlineItems()).hasSize(4);
        assertThat(view.outlineItems().get(0).name()).isEqualTo("Web 全栈");
        assertThat(view.outlineItems()).filteredOn(item -> "LESSON".equals(item.level())).hasSize(1);
        assertThat(view.simulated()).isFalse();
    }

    @Test
    void generateDraftFallsBackToLocalTemplateWhenWorkflowResultIsSimulated() {
        when(versionMapper.selectCount(any())).thenReturn(0L);
        when(versionMapper.insert(any(CourseVersionEntity.class))).thenReturn(1);
        when(itemMapper.insert(any(CourseOutlineItemEntity.class))).thenReturn(1);
        when(aiInvocationService.create(any(CreateAiInvocationRequest.class)))
                .thenReturn(invocationView("3", "11", true));
        AiWorkflow workflow = publishedWorkflow();
        when(workflowRepository.findWorkflowByCode("COURSE_DRAFT")).thenReturn(Optional.of(workflow));
        when(workflowService.invoke(any(Long.class), any()))
                .thenReturn(new AiWorkflowRunView(7L, "COURSE_DRAFT", true,
                        List.of(new AiWorkflowRunView.StepRun(1, "COURSE_OUTLINE_DRAFT", "v1",
                                "academic_course_outline_item", true,
                                "{\"items\":[{\"level\":\"STAGE\",\"name\":\"模拟\",\"parentIndex\":-1}]}",
                                null, null, true))));

        CourseDraftView view = service.generateCourseDraft(new CourseDraftRequest(
                "9503-v1", "Web 全栈课程", "2001", "v1", List.of("需求分析", "前后端联调")));

        assertThat(view.unreviewedCount()).isEqualTo(7);
        assertThat(view.outlineItems().get(0).name()).isEqualTo("草案-Web 全栈课程");
    }

    @Test
    void reviewDraftMarksOnlyRequestedItemsAndAllowsPublishAfterLessonReviewed() {
        CourseVersionEntity version = new CourseVersionEntity();
        version.setId(9501L);
        version.setStatus("DRAFT");
        when(versionMapper.selectById(9501L)).thenReturn(version);
        when(itemMapper.selectList(any())).thenReturn(List.of(
                item(1L, "STAGE", false),
                item(2L, "TOPIC", false),
                item(3L, "CHAPTER", false),
                item(4L, "LESSON", false)));

        DraftReviewView view = service.reviewDraft("9501", new DraftReviewRequest(List.of("4")));

        assertThat(view.reviewedCount()).isEqualTo(1);
        assertThat(view.unreviewedCount()).isEqualTo(3);
        assertThat(view.canPublish()).isTrue();
        verify(itemMapper).updateById(any(CourseOutlineItemEntity.class));
    }

    @Test
    void reviewDraftRejectsForeignItemAndPublishedVersion() {
        CourseVersionEntity version = new CourseVersionEntity();
        version.setId(9501L);
        version.setStatus("DRAFT");
        when(versionMapper.selectById(9501L)).thenReturn(version);
        when(itemMapper.selectList(any())).thenReturn(List.of(item(1L, "LESSON", false)));

        assertThatThrownBy(() -> service.reviewDraft("9501", new DraftReviewRequest(List.of("99"))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        version.setStatus("PUBLISHED");
        assertThatThrownBy(() -> service.reviewDraft("9501", new DraftReviewRequest(List.of("1"))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    private static AiWorkflow publishedWorkflow() {
        AiWorkflow workflow = mock(AiWorkflow.class);
        when(workflow.id()).thenReturn(7L);
        when(workflow.status()).thenReturn(AiWorkflowStatus.PUBLISHED);
        return workflow;
    }

    private static AiInvocationDetailView invocationView(String id, String taskId, boolean simulated) {
        AiInvocationView invocation = new AiInvocationView(id, "COURSE_DRAFT", "9501-v1",
                "COURSE_OUTLINE_DRAFT", "v1", null, "2001", "PENDING",
                "academic_course_version/9501", simulated, null, null, null, null, null, null, null, null);
        return new AiInvocationDetailView(invocation, List.of(), taskId);
    }

    private static CourseOutlineItemEntity item(long id, String level, boolean aiReviewed) {
        CourseOutlineItemEntity entity = new CourseOutlineItemEntity();
        entity.setId(id);
        entity.setCourseVersionId(9501L);
        entity.setLevel(level);
        entity.setName("课题" + id);
        entity.setStandardHours(2);
        entity.setStatus("ACTIVE");
        entity.setAiReviewed(aiReviewed);
        return entity;
    }
}
