package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.AcademicResourceRequests.AddVersionRequest;
import com.zxcampus.academic.dto.AcademicResourceRequests.CreateResourceRequest;
import com.zxcampus.academic.dto.AcademicResourceRequests.DeliverRequest;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceDeliveryView;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceVersionView;
import com.zxcampus.academic.dto.AcademicResourceViews.ResourceView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.CourseOutlineItemEntity;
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
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.platform.service.PlatformClassScope;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 甲05（D3）：项目库、资料版本与按分工下发。
 * 下发给老师时只写下发记录，不创建学生作业；记录保留下发当时的资料快照，项目库后续更新不影响旧引用。
 */
@Service
public class AcademicResourceService {

    private final ProjectResourceMapper resourceMapper;
    private final ResourceVersionMapper versionMapper;
    private final ResourceDeliveryMapper deliveryMapper;
    private final ClassMapper classMapper;
    private final TeacherMapper teacherMapper;
    private final CourseOutlineItemMapper outlineItemMapper;
    private final PlatformAccessService platformAccess;

    public AcademicResourceService(
            ProjectResourceMapper resourceMapper,
            ResourceVersionMapper versionMapper,
            ResourceDeliveryMapper deliveryMapper,
            ClassMapper classMapper,
            TeacherMapper teacherMapper,
            CourseOutlineItemMapper outlineItemMapper,
            PlatformAccessService platformAccess) {
        this.resourceMapper = resourceMapper;
        this.versionMapper = versionMapper;
        this.deliveryMapper = deliveryMapper;
        this.classMapper = classMapper;
        this.teacherMapper = teacherMapper;
        this.outlineItemMapper = outlineItemMapper;
        this.platformAccess = platformAccess;
    }

    public List<ResourceView> listResources() {
        return resourceMapper.selectList(Wrappers.lambdaQuery(ProjectResourceEntity.class)
                        .eq(ProjectResourceEntity::getStatus, "ACTIVE")
                        .orderByAsc(ProjectResourceEntity::getResourceCode))
                .stream().map(AcademicResourceService::toView).toList();
    }

    @Transactional
    public ResourceView createResource(CreateResourceRequest request) {
        String code = request.resourceCode().trim();
        if (resourceMapper.selectCount(Wrappers.lambdaQuery(ProjectResourceEntity.class)
                .eq(ProjectResourceEntity::getResourceCode, code)) > 0) {
            throw conflict("DUPLICATE_RESOURCE_CODE", "项目库编码已存在");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ProjectResourceEntity entity = new ProjectResourceEntity();
        entity.setResourceCode(code);
        entity.setName(request.name().trim());
        entity.setRepoUrl(blankToNull(request.repoUrl()));
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            resourceMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw conflict("DUPLICATE_RESOURCE_CODE", "项目库编码已存在");
        }
        return toView(entity);
    }

    public List<ResourceVersionView> listVersions(String resourceId) {
        Long id = parseId(resourceId, "resourceId");
        requireResource(id);
        return versionMapper.selectList(Wrappers.lambdaQuery(ResourceVersionEntity.class)
                        .eq(ResourceVersionEntity::getResourceId, id)
                        .orderByDesc(ResourceVersionEntity::getVersionNo))
                .stream().map(AcademicResourceService::toView).toList();
    }

    @Transactional
    public ResourceVersionView addVersion(String resourceId, AddVersionRequest request) {
        Long id = parseId(resourceId, "resourceId");
        requireResource(id);
        Integer max = versionMapper.selectList(Wrappers.lambdaQuery(ResourceVersionEntity.class)
                        .eq(ResourceVersionEntity::getResourceId, id))
                .stream().map(ResourceVersionEntity::getVersionNo).max(Integer::compareTo).orElse(0);
        ResourceVersionEntity entity = new ResourceVersionEntity();
        entity.setResourceId(id);
        entity.setVersionNo(max + 1);
        entity.setChecklist(request.checklist().trim());
        entity.setFileRefIds(blankToNull(request.fileRefIds()));
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
        versionMapper.insert(entity);
        return toView(entity);
    }

    @Transactional
    public ResourceDeliveryView deliver(PlatformUserPrincipal principal, DeliverRequest request) {
        Long versionId = parseId(request.resourceVersionId(), "resourceVersionId");
        ResourceVersionEntity version = versionMapper.selectById(versionId);
        if (version == null || !"ACTIVE".equals(version.getStatus())) {
            throw ApiException.notFound("RESOURCE_VERSION_NOT_FOUND", "未找到该资料版本");
        }
        ProjectResourceEntity resource = requireResource(version.getResourceId());
        Long classId = parseId(request.classId(), "classId");
        Long teacherId = parseId(request.teacherId(), "teacherId");

        ClassEntity schoolClass = classMapper.selectById(classId);
        if (schoolClass == null || !"ACTIVE".equals(schoolClass.getStatus())) {
            throw ApiException.notFound("CLASS_NOT_FOUND", "未找到该班级");
        }
        TeacherEntity teacher = teacherMapper.selectById(teacherId);
        if (teacher == null || !"ACTIVE".equals(teacher.getStatus())) {
            throw ApiException.notFound("TEACHER_NOT_FOUND", "未找到该老师");
        }
        if (teacher.getAccountId() == null) {
            throw forbidden("DELIVERY_OUT_OF_SCOPE", "老师未绑定平台账号，阻止下发");
        }
        PlatformUserPrincipal teacherPrincipal = new PlatformUserPrincipal(
                parseId(teacher.getAccountId(), "teacher.accountId"),
                teacher.getName(), "", teacher.getName(), teacher.getStatus(), List.of("TEACHER"));
        PlatformClassScope teacherScope = platformAccess.classScope(teacherPrincipal);
        if (!teacherScope.covers(classId) || !platformAccess.canAccessClass(principal, classId)) {
            throw forbidden("DELIVERY_OUT_OF_SCOPE", "班级或老师超出分工，阻止下发");
        }
        validateCourseBinding(request.courseVersionId(), request.outlineItemId());

        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ResourceDeliveryEntity entity = new ResourceDeliveryEntity();
        entity.setResourceVersionId(versionId);
        entity.setClassId(classId);
        entity.setTeacherId(teacherId);
        entity.setCourseVersionId(parseId(request.courseVersionId(), "courseVersionId"));
        entity.setOutlineItemId(parseId(request.outlineItemId(), "outlineItemId"));
        entity.setResourceName(resource.getName());
        entity.setVersionNo(version.getVersionNo());
        entity.setRepoUrl(resource.getRepoUrl());
        entity.setChecklist(version.getChecklist());
        entity.setFileRefIds(version.getFileRefIds());
        entity.setStatus("DELIVERED");
        entity.setDeliveredBy(principal == null ? null : principal.getAccountId());
        entity.setDeliveredAt(now);
        deliveryMapper.insert(entity);
        return toView(entity);
    }

    public List<ResourceDeliveryView> listDeliveries(PlatformUserPrincipal principal) {
        List<ResourceDeliveryEntity> all = deliveryMapper.selectList(
                Wrappers.lambdaQuery(ResourceDeliveryEntity.class)
                        .orderByDesc(ResourceDeliveryEntity::getDeliveredAt)
                        .orderByDesc(ResourceDeliveryEntity::getId));
        if (platformAccess.isAdmin(principal)) {
            return all.stream().map(AcademicResourceService::toView).toList();
        }
        List<Long> allowed = platformAccess.accessibleClassIds(principal);
        return all.stream()
                .filter(item -> allowed.contains(item.getClassId()))
                .map(AcademicResourceService::toView).toList();
    }

    public ResourceDeliveryView getDelivery(PlatformUserPrincipal principal, String deliveryId) {
        ResourceDeliveryEntity entity = deliveryMapper.selectById(parseId(deliveryId, "deliveryId"));
        if (entity == null) {
            throw ApiException.notFound("DELIVERY_NOT_FOUND", "未找到该下发记录");
        }
        if (!platformAccess.canAccessClass(principal, entity.getClassId())) {
            throw forbidden("CLASS_SCOPE_DENIED", "无权查看该班级的下发记录");
        }
        return toView(entity);
    }

    private void validateCourseBinding(String courseVersionId, String outlineItemId) {
        Long outlineId = parseId(outlineItemId, "outlineItemId");
        if (outlineId == null) {
            return;
        }
        CourseOutlineItemEntity item = outlineItemMapper.selectById(outlineId);
        if (item == null || !"LESSON".equals(item.getLevel())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "outlineItemId 必须为有效课题");
        }
        Long versionId = parseId(courseVersionId, "courseVersionId");
        if (versionId != null && !versionId.equals(item.getCourseVersionId())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "课题不属于所选课程版本");
        }
    }

    private ProjectResourceEntity requireResource(Long id) {
        ProjectResourceEntity entity = resourceMapper.selectById(id);
        if (entity == null || !"ACTIVE".equals(entity.getStatus())) {
            throw ApiException.notFound("RESOURCE_NOT_FOUND", "未找到该项目库资源");
        }
        return entity;
    }

    private static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字");
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }

    private static ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }

    private static ResourceView toView(ProjectResourceEntity entity) {
        return new ResourceView(String.valueOf(entity.getId()), entity.getResourceCode(),
                entity.getName(), entity.getRepoUrl(), entity.getStatus());
    }

    private static ResourceVersionView toView(ResourceVersionEntity entity) {
        return new ResourceVersionView(String.valueOf(entity.getId()), String.valueOf(entity.getResourceId()),
                entity.getVersionNo(), entity.getChecklist(), entity.getFileRefIds(), entity.getStatus());
    }

    private static ResourceDeliveryView toView(ResourceDeliveryEntity entity) {
        return new ResourceDeliveryView(
                String.valueOf(entity.getId()), String.valueOf(entity.getResourceVersionId()),
                entity.getResourceName(), entity.getVersionNo(), entity.getRepoUrl(),
                entity.getChecklist(), entity.getFileRefIds(),
                String.valueOf(entity.getClassId()), String.valueOf(entity.getTeacherId()),
                entity.getCourseVersionId() == null ? null : String.valueOf(entity.getCourseVersionId()),
                entity.getOutlineItemId() == null ? null : String.valueOf(entity.getOutlineItemId()),
                entity.getStatus(), entity.getDeliveredAt());
    }
}
