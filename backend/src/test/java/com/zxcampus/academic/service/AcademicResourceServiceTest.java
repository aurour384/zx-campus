package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.AcademicResourceRequests.AddVersionRequest;
import com.zxcampus.academic.dto.AcademicResourceRequests.CreateResourceRequest;
import com.zxcampus.academic.dto.AcademicResourceRequests.DeliverRequest;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceDeliveryView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.ProjectResourceEntity;
import com.zxcampus.academic.entity.ResourceDeliveryEntity;
import com.zxcampus.academic.entity.ResourceVersionEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.CourseOutlineItemMapper;
import com.zxcampus.academic.mapper.ProjectResourceMapper;
import com.zxcampus.academic.mapper.ResourceDeliveryMapper;
import com.zxcampus.academic.mapper.ResourceVersionMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.mapper.PlatformScopeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AcademicResourceServiceTest {

    @Mock private ProjectResourceMapper resourceMapper;
    @Mock private ResourceVersionMapper versionMapper;
    @Mock private ResourceDeliveryMapper deliveryMapper;
    @Mock private ClassMapper classMapper;
    @Mock private TeacherMapper teacherMapper;
    @Mock private CourseOutlineItemMapper outlineItemMapper;
    @Mock private PlatformScopeMapper scopeMapper;

    private AcademicResourceService service;

    @BeforeEach
    void setUp() {
        service = new AcademicResourceService(resourceMapper, versionMapper, deliveryMapper,
                classMapper, teacherMapper, outlineItemMapper, new PlatformAccessService(scopeMapper));
    }

    private static PlatformUserPrincipal principal(Long accountId, String role) {
        return new PlatformUserPrincipal(accountId, "u" + accountId, "hash", "用户", "ACTIVE", List.of(role));
    }

    @Test
    void deliverSnapshotsVersionAndDoesNotCreateStudentAssignment() {
        PlatformUserPrincipal admin = principal(1L, "ADMIN");
        ProjectResourceEntity resource = resource(9001L, "RES-01", "项目库一", "https://repo.example/1");
        ResourceVersionEntity version = version(9101L, 9001L, 1, "清单 v1", "3,4");
        ClassEntity schoolClass = new ClassEntity();
        schoolClass.setId(1001L);
        schoolClass.setStatus("ACTIVE");
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(2001L);
        teacher.setAccountId("2001");
        teacher.setStatus("ACTIVE");

        when(versionMapper.selectById(9101L)).thenReturn(version);
        when(resourceMapper.selectById(9001L)).thenReturn(resource);
        when(classMapper.selectById(1001L)).thenReturn(schoolClass);
        when(teacherMapper.selectById(2001L)).thenReturn(teacher);
        when(scopeMapper.findTeacherClassIds("2001")).thenReturn(List.of(1001L));
        when(scopeMapper.findAllActiveClassIds()).thenReturn(List.of(1001L, 1002L));
        List<ResourceDeliveryEntity> stored = new java.util.ArrayList<>();
        doAnswer(invocation -> {
            ResourceDeliveryEntity entity = invocation.getArgument(0);
            entity.setId(9201L);
            stored.add(entity);
            return 1;
        }).when(deliveryMapper).insert(any(ResourceDeliveryEntity.class));
        when(deliveryMapper.selectList(any())).thenAnswer(invocation -> stored);

        ResourceDeliveryView view = service.deliver(admin, new DeliverRequest("9101", "1001", "2001", null, null));

        assertThat(view.deliveryId()).isEqualTo("9201");
        assertThat(view.resourceName()).isEqualTo("项目库一");
        assertThat(view.versionNo()).isEqualTo(1);
        assertThat(view.checklist()).isEqualTo("清单 v1");
        assertThat(view.fileRefIds()).isEqualTo("3,4");
        assertThat(view.repoUrl()).isEqualTo("https://repo.example/1");
        // 项目库后续版本更新不影响旧下发快照
        version.setChecklist("清单 v2");
        resource.setName("改名后的项目库");
        assertThat(service.listDeliveries(admin)).extracting("checklist").containsExactly("清单 v1");
        assertThat(service.listDeliveries(admin)).extracting("resourceName").containsExactly("项目库一");
    }

    @Test
    void deliverOutOfAssignmentScopeIsForbidden() {
        PlatformUserPrincipal admin = principal(1L, "ADMIN");
        when(versionMapper.selectById(9101L)).thenReturn(version(9101L, 9001L, 1, "清单 v1", "3"));
        when(resourceMapper.selectById(9001L)).thenReturn(resource(9001L, "RES-01", "项目库一", null));
        ClassEntity schoolClass = new ClassEntity();
        schoolClass.setId(1002L);
        schoolClass.setStatus("ACTIVE");
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(2001L);
        teacher.setAccountId("2001");
        teacher.setStatus("ACTIVE");
        when(classMapper.selectById(1002L)).thenReturn(schoolClass);
        when(teacherMapper.selectById(2001L)).thenReturn(teacher);
        when(scopeMapper.findTeacherClassIds("2001")).thenReturn(List.of(1001L));

        assertThatThrownBy(() -> service.deliver(admin, new DeliverRequest("9101", "1002", "2001", null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("DELIVERY_OUT_OF_SCOPE");
                });
    }

    @Test
    void teacherOnlyListsDeliveriesOfOwnScopedClasses() {
        PlatformUserPrincipal teacher = principal(2001L, "TEACHER");
        when(scopeMapper.findTeacherClassIds("2001")).thenReturn(List.of(1001L));
        when(deliveryMapper.selectList(any())).thenReturn(List.of(
                delivery(9201L, 1001L, 2001L),
                delivery(9202L, 1002L, 2002L)));

        assertThat(service.listDeliveries(teacher)).extracting("deliveryId").containsExactly("9201");
    }

    @Test
    void addVersionIncrementsVersionNumber() {
        when(resourceMapper.selectById(9001L)).thenReturn(resource(9001L, "RES-01", "项目库一", null));
        when(versionMapper.selectList(any())).thenReturn(List.of(version(9101L, 9001L, 2, "清单 v2", null)));
        AtomicLong seq = new AtomicLong(9102);
        doAnswer(invocation -> {
            ResourceVersionEntity entity = invocation.getArgument(0);
            entity.setId(seq.getAndIncrement());
            return 1;
        }).when(versionMapper).insert(any(ResourceVersionEntity.class));

        var view = service.addVersion("9001", new AddVersionRequest("清单 v3", "5,6"));

        assertThat(view.versionNo()).isEqualTo(3);
        assertThat(view.fileRefIds()).isEqualTo("5,6");
    }

    private static ProjectResourceEntity resource(Long id, String code, String name, String repoUrl) {
        ProjectResourceEntity entity = new ProjectResourceEntity();
        entity.setId(id);
        entity.setResourceCode(code);
        entity.setName(name);
        entity.setRepoUrl(repoUrl);
        entity.setStatus("ACTIVE");
        return entity;
    }

    private static ResourceVersionEntity version(Long id, Long resourceId, int no, String checklist, String fileRefIds) {
        ResourceVersionEntity entity = new ResourceVersionEntity();
        entity.setId(id);
        entity.setResourceId(resourceId);
        entity.setVersionNo(no);
        entity.setChecklist(checklist);
        entity.setFileRefIds(fileRefIds);
        entity.setStatus("ACTIVE");
        return entity;
    }

    private static ResourceDeliveryEntity delivery(Long id, Long classId, Long teacherId) {
        ResourceDeliveryEntity entity = new ResourceDeliveryEntity();
        entity.setId(id);
        entity.setClassId(classId);
        entity.setTeacherId(teacherId);
        entity.setResourceName("项目库一");
        entity.setVersionNo(1);
        entity.setChecklist("清单 v1");
        return entity;
    }
}
