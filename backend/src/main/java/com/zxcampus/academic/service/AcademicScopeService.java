package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.platform.service.PlatformClassScope;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 按当前登录账号的实际分工过滤教务只读数据。
 * 范围统一复用丁02 平台班级范围（PlatformAccessService.classScope）：
 * 管理员不限制；教师取班主任或甲04 已生效教学分工；学生取当前班级；
 * 一次操作只取当前活动角色，不拼接多角色权限。
 */
@Service
public class AcademicScopeService {

    private final ClassMapper classMapper;
    private final AcademicDirectoryService directoryService;
    private final PlatformAccessService platformAccess;

    public AcademicScopeService(
            ClassMapper classMapper,
            AcademicDirectoryService directoryService,
            PlatformAccessService platformAccess) {
        this.classMapper = classMapper;
        this.directoryService = directoryService;
        this.platformAccess = platformAccess;
    }

    public List<ClassView> listVisibleClasses(PlatformUserPrincipal principal) {
        Set<Long> visible = visibleClassIds(principal);
        if (visible == null) {
            return directoryService.listClasses();
        }
        if (visible.isEmpty()) {
            return List.of();
        }
        return classMapper.selectList(Wrappers.lambdaQuery(ClassEntity.class)
                        .in(ClassEntity::getId, visible)
                        .orderByAsc(ClassEntity::getClassCode))
                .stream()
                .map(AcademicDirectoryService::toClassView)
                .toList();
    }

    public RosterView getScopedRoster(PlatformUserPrincipal principal, String classId) {
        Long id = parseId(classId, "classId");
        Set<Long> visible = visibleClassIds(principal);
        if (visible != null && !visible.contains(id)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CLASS_SCOPE_DENIED", "无权查看该班级名册");
        }
        return directoryService.getRoster(classId);
    }

    /** 返回当前账号可见班级 ID；null 表示 ADMIN 不限制。 */
    public Set<Long> visibleClassIds(PlatformUserPrincipal principal) {
        PlatformClassScope scope = platformAccess.classScope(principal);
        if (scope.allClasses()) {
            return null;
        }
        return new HashSet<>(scope.classIds());
    }

    private static Long parseId(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 不能为空");
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", fieldName + " 必须为数字");
        }
    }
}
