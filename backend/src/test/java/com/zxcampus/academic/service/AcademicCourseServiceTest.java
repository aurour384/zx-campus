package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.CoursePublicationView;
import com.zxcampus.academic.dto.CourseVersionRequest;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.OutlineImportRequest;
import com.zxcampus.academic.dto.OutlineImportView;
import com.zxcampus.academic.dto.OutlineItemRequest;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
import com.zxcampus.academic.entity.CourseVersionEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.entity.TrainingPlanEntity;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.CourseVersionMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.academic.mapper.TrainingPlanMapper;
import com.zxcampus.common.api.ApiException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AcademicCourseServiceTest {

    @Mock
    private CourseVersionMapper versionMapper;

    @Mock
    private CourseOutlineItemMapper itemMapper;

    @Mock
    private TrainingPlanMapper trainingPlanMapper;

    @Mock
    private TeachingAssignmentMapper assignmentMapper;

    private AcademicCourseService service;

    @BeforeEach
    void setUp() {
        service = new AcademicCourseService(versionMapper, itemMapper, trainingPlanMapper, assignmentMapper);
    }

    @Test
    void duplicateVersionCodeReturns409() {
        when(versionMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.createCourseVersion(new CourseVersionRequest("4001", "旧版")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("DUPLICATE_COURSE_VERSION_CODE");
                });
    }

    @Test
    void addOutlineItemValidatesHierarchyAndDuplicateName() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        when(itemMapper.selectById(1L)).thenReturn(item(1L, 4001L, null, "STAGE", "阶段一"));
        when(itemMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.addOutlineItem(new OutlineItemRequest(
                "4001", "1", "TOPIC", "阶段一", null, 4, 1, true)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void publishExcludesDisabledAndUnreviewedAiLessonsAndLocksVersion() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        when(itemMapper.selectList(any())).thenReturn(List.of(
                item(1L, 4001L, null, "STAGE", "阶段一"),
                item(2L, 4001L, 1L, "TOPIC", "专题一"),
                item(3L, 4001L, 2L, "CHAPTER", "章节一"),
                lesson(4L, 4001L, 3L, "课题一", 6, true),
                lesson(5L, 4001L, 3L, "课题二", 4, true),
                lesson(6L, 4001L, 3L, "停用课题", 8, false, "DISABLED"),
                lesson(7L, 4001L, 3L, "未核对AI课题", 10, false, "ACTIVE")));
        when(versionMapper.updateById(any(CourseVersionEntity.class))).thenReturn(1);

        CoursePublicationView view = service.publishCourseVersion("4001");

        assertThat(view.stageCount()).isEqualTo(1);
        assertThat(view.topicCount()).isEqualTo(1);
        assertThat(view.chapterCount()).isEqualTo(1);
        assertThat(view.lessonCount()).isEqualTo(2);
        assertThat(view.totalHours()).isEqualTo(10);
        assertThat(view.publishedAt()).isNotNull();
    }

    @Test
    void addOutlineItemToPublishedVersionReturns409() {
        CourseVersionEntity published = draftVersion();
        published.setStatus("PUBLISHED");
        when(versionMapper.selectById(4001L)).thenReturn(published);

        assertThatThrownBy(() -> service.addOutlineItem(new OutlineItemRequest(
                "4001", null, "STAGE", "阶段一", null, 2, 1, true)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("COURSE_VERSION_LOCKED"));
    }

    @Test
    void createVersionReturnsStringId() {
        when(versionMapper.selectCount(any())).thenReturn(0L);
        doAnswer(invocation -> {
            CourseVersionEntity entity = invocation.getArgument(0);
            entity.setId(4001L);
            return 1;
        }).when(versionMapper).insert(any(CourseVersionEntity.class));

        CourseVersionView view = service.createCourseVersion(new CourseVersionRequest("4002", "新版"));

        assertThat(view.courseVersionId()).isEqualTo("4001");
        assertThat(view.status()).isEqualTo("DRAFT");
    }

    @Test
    void listOutlineItemsReturnsParentBeforeChildEvenWhenChildSortOrderIsSmaller() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        // 模拟排序值：子项 1 排在父项 9 之前，返回时仍应父先于子
        when(itemMapper.selectList(any())).thenReturn(List.of(
                childWithSort(5L, 1L, "课题一", 1),
                parentWithSort(1L, "阶段一", 9)));

        var items = service.listOutlineItems("4001");

        assertThat(items).extracting("itemId").containsExactly("1", "5");
    }

    @Test
    void importSkipsDuplicateNamesAndIgnoresExtraSourceColumns() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        when(itemMapper.selectList(any())).thenReturn(List.of(item(1L, 4001L, null, "STAGE", "阶段一")));
        java.util.concurrent.atomic.AtomicLong seq = new java.util.concurrent.atomic.AtomicLong(10);
        doAnswer(invocation -> {
            CourseOutlineItemEntity entity = invocation.getArgument(0);
            entity.setId(seq.getAndIncrement());
            return 1;
        }).when(itemMapper).insert(any(CourseOutlineItemEntity.class));

        OutlineImportView view = service.importOutlineItems("4001", new OutlineImportRequest(List.of(
                new OutlineImportRequest.OutlineImportRow("stage", null, null, "阶段一", null, 2, 1, true),
                new OutlineImportRequest.OutlineImportRow("TOPIC", null, "阶段一", "专题一", null, 2, 2, true),
                new OutlineImportRequest.OutlineImportRow("CHAPTER", null, "专题一", "章节一", null, 2, 3, true),
                new OutlineImportRequest.OutlineImportRow("LESSON", null, "章节一", "课题一", "Vue", 4, 1, true),
                new OutlineImportRequest.OutlineImportRow("LESSON", null, "章节一", "课题一", "Vue", 6, 2, true))));

        assertThat(view.created()).isEqualTo(3);
        assertThat(view.skipped()).isEqualTo(2);
        assertThat(view.skippedNames()).containsExactly("阶段一", "课题一");
        assertThat(view.items()).extracting("name").containsExactly("专题一", "章节一", "课题一");
        assertThat(view.items()).extracting("parentId").containsExactly("1", "10", "11");
    }

    @Test
    void exportOnlyReturnsCurrentFilteredScope() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        when(itemMapper.selectList(any())).thenReturn(List.of(
                item(1L, 4001L, null, "STAGE", "Java 阶段"),
                lesson(2L, 4001L, 1L, "Vue 课题", 6, true),
                lesson(3L, 4001L, 1L, "未核对课题", 8, false)));

        assertThat(service.exportOutlineItems("4001", "vue", "LESSON", "ACTIVE", true))
                .extracting("name").containsExactly("Vue 课题");
        assertThat(service.exportOutlineItems("4001", null, "LESSON", null, null))
                .extracting("name").containsExactly("Vue 课题", "未核对课题");
    }

    @Test
    void importToPublishedVersionReturns409() {
        CourseVersionEntity published = draftVersion();
        published.setStatus("PUBLISHED");
        when(versionMapper.selectById(4001L)).thenReturn(published);

        assertThatThrownBy(() -> service.importOutlineItems("4001", new OutlineImportRequest(List.of(
                new OutlineImportRequest.OutlineImportRow("STAGE", null, null, "阶段一", null, 2, 1, true)))))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode()).isEqualTo("COURSE_VERSION_LOCKED"));
    }

    @Test
    void revisePublishedVersionCopiesOutlineAsDraftWithNextCode() {
        CourseVersionEntity source = draftVersion();
        source.setStatus("PUBLISHED");
        CourseVersionEntity revision = revisionOf("4001-v2");
        revision.setId(4002L);
        when(versionMapper.selectById(anyLong())).thenAnswer(invocation -> invocation.getArgument(0).equals(4002L)
                ? revision : source);
        // 新编码按父版本名下已有序号递推；已存在的 4001-v2 不在列表中，故本次生成为 4001-v2
        when(versionMapper.selectList(any())).thenReturn(List.of());
        List<CourseOutlineItemEntity> outline = List.of(
                item(1L, 4001L, null, "STAGE", "阶段一"),
                item(2L, 4001L, 1L, "TOPIC", "专题一"),
                lesson(3L, 4001L, 2L, "课题一", 6, true, "DISABLED", "LESSON"));
        // 复制后按新版本 id 查目录：模拟真实落库，子项的 parent_id 指向新版本里的新 id
        when(itemMapper.selectList(any())).thenAnswer(invocation -> newOutlineFor(4002L, outline));
        doAnswer(invocation -> {
            CourseOutlineItemEntity entity = invocation.getArgument(0);
            entity.setId(switch (entity.getLevel()) {
                case "STAGE" -> 100L;
                case "TOPIC" -> 101L;
                default -> 102L;
            });
            return 1;
        }).when(itemMapper).insert(any(CourseOutlineItemEntity.class));
        doAnswer(invocation -> {
            CourseVersionEntity entity = invocation.getArgument(0);
            entity.setId(4002L);
            return 1;
        }).when(versionMapper).insert(any(CourseVersionEntity.class));

        var view = service.reviseCourseVersion("4001");

        assertThat(view.versionCode()).isEqualTo("4001-v2");
        assertThat(view.status()).isEqualTo("DRAFT");
        assertThat(view.name()).isEqualTo("旧版（修订）");
        assertThat(view.sourceVersionCode()).isEqualTo("4001");
        assertThat(view.copiedItems()).isEqualTo(3);
        assertThat(view.items()).extracting("name").containsExactly("阶段一", "专题一", "课题一");
        assertThat(view.items()).extracting("parentId").containsExactly(null, "100", "101");
        // 停用与核对标记原样带过去，发布时仍按 isEligible 过滤
        assertThat(view.items().get(2).status()).isEqualTo("DISABLED");
    }

    @Test
    void reviseDraftVersionReturns409() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());

        assertThatThrownBy(() -> service.reviseCourseVersion("4001"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("COURSE_VERSION_NOT_PUBLISHED");
                });
    }

    @Test
    void nextRevisionCodeContinuesExistingRevisionLine() {
        when(versionMapper.selectList(any()))
                .thenReturn(List.of(revisionOf("4001-v2"), revisionOf("4001-v3")))
                .thenReturn(List.of());

        assertThat(service.nextRevisionCode("4001")).isEqualTo("4001-v4");
        assertThat(service.nextRevisionCode("5001")).isEqualTo("5001-v2");
    }

    @Test
    void publishRejectsVersionWhoseClassesAlreadyHaveAssignments() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        TrainingPlanEntity plan = new TrainingPlanEntity();
        plan.setId(900L);
        plan.setClassId(7L);
        plan.setCourseVersionId(4001L);
        plan.setStatus("ACTIVE");
        when(trainingPlanMapper.selectList(any())).thenReturn(List.of(plan));
        when(assignmentMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.publishCourseVersion("4001"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("COURSE_VERSION_ASSIGNMENT_EXISTS");
                });
    }

    @Test
    void publishAllowsVersionBoundToClassWithoutAssignments() {
        when(versionMapper.selectById(4001L)).thenReturn(draftVersion());
        TrainingPlanEntity plan = new TrainingPlanEntity();
        plan.setId(900L);
        plan.setClassId(7L);
        plan.setCourseVersionId(4001L);
        plan.setStatus("ACTIVE");
        when(trainingPlanMapper.selectList(any())).thenReturn(List.of(plan));
        when(assignmentMapper.selectCount(any())).thenReturn(0L);
        when(itemMapper.selectList(any())).thenReturn(List.of(lesson(4L, 4001L, null, "课题一", 6, true)));
        when(versionMapper.updateById(any(CourseVersionEntity.class))).thenReturn(1);

        assertThat(service.publishCourseVersion("4001").lessonCount()).isEqualTo(1);
    }

    /** 按源目录的层级关系，为指定版本造一份 parent_id 已重映射的目录，模拟复制落库后的查询结果。 */
    private static List<CourseOutlineItemEntity> newOutlineFor(Long versionId, List<CourseOutlineItemEntity> source) {
        Map<Long, Long> mapping = new java.util.HashMap<>();
        List<CourseOutlineItemEntity> copies = new java.util.ArrayList<>();
        for (CourseOutlineItemEntity item : source) {
            long newId = 100L + copies.size();
            CourseOutlineItemEntity copy = item(newId, versionId,
                    item.getParentId() == null ? null : mapping.get(item.getParentId()),
                    item.getLevel(), item.getName());
            copy.setStatus(item.getStatus());
            copy.setStandardHours(item.getStandardHours());
            mapping.put(item.getId(), newId);
            copies.add(copy);
        }
        return copies;
    }

    private static CourseVersionEntity revisionOf(String versionCode) {
        CourseVersionEntity entity = new CourseVersionEntity();
        entity.setVersionCode(versionCode);
        entity.setStatus("DRAFT");
        return entity;
    }

    private static CourseOutlineItemEntity parentWithSort(Long id, String name, int sortOrder) {
        CourseOutlineItemEntity entity = item(id, 4001L, null, "STAGE", name);
        entity.setSortOrder(sortOrder);
        return entity;
    }

    private static CourseOutlineItemEntity childWithSort(Long id, Long parentId, String name, int sortOrder) {
        CourseOutlineItemEntity entity = lesson(id, 4001L, parentId, name, 6, true);
        entity.setSortOrder(sortOrder);
        return entity;
    }

    private static CourseVersionEntity draftVersion() {
        CourseVersionEntity entity = new CourseVersionEntity();
        entity.setId(4001L);
        entity.setVersionCode("4001");
        entity.setName("旧版");
        entity.setStatus("DRAFT");
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());
        return entity;
    }

    private static CourseOutlineItemEntity item(Long id, Long versionId, Long parentId,
            String level, String name) {
        return lesson(id, versionId, parentId, name, 0, true, "ACTIVE", level);
    }

    private static CourseOutlineItemEntity lesson(Long id, Long versionId, Long parentId,
            String name, int hours, boolean aiReviewed) {
        return lesson(id, versionId, parentId, name, hours, aiReviewed, "ACTIVE", "LESSON");
    }

    private static CourseOutlineItemEntity lesson(Long id, Long versionId, Long parentId,
            String name, int hours, boolean aiReviewed, String status) {
        return lesson(id, versionId, parentId, name, hours, aiReviewed, status, "LESSON");
    }

    private static CourseOutlineItemEntity lesson(Long id, Long versionId, Long parentId,
            String name, int hours, boolean aiReviewed, String status, String level) {
        CourseOutlineItemEntity entity = new CourseOutlineItemEntity();
        entity.setId(id);
        entity.setCourseVersionId(versionId);
        entity.setParentId(parentId);
        entity.setLevel(level);
        entity.setName(name);
        entity.setStandardHours(hours);
        entity.setSortOrder(1);
        entity.setStatus(status);
        entity.setAiReviewed(aiReviewed);
        return entity;
    }
}
