package com.zxcampus.platform.service;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.mapper.PlatformScopeMapper;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 平台侧操作权与班级范围计算。一次操作只按当前活动角色计算，不能拼接其他角色；
 * 教师范围取班主任或甲04 已生效教学分工，学生取当前班级，管理员为全部班级。
 */
@Service
public class PlatformAccessService {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_TEACHER = "TEACHER";
    public static final String ROLE_STUDENT = "STUDENT";

    private final PlatformScopeMapper scopeMapper;

    public PlatformAccessService(PlatformScopeMapper scopeMapper) {
        this.scopeMapper = scopeMapper;
    }

    public boolean isAdmin(PlatformUserPrincipal principal) {
        return hasRole(principal, ROLE_ADMIN);
    }

    public boolean isTeacher(PlatformUserPrincipal principal) {
        return hasRole(principal, ROLE_TEACHER);
    }

    public boolean isStudent(PlatformUserPrincipal principal) {
        return hasRole(principal, ROLE_STUDENT);
    }

    public boolean hasRole(PlatformUserPrincipal principal, String roleCode) {
        return principal != null && principal.getRoleCodes().contains(roleCode);
    }

    public void requireAdmin(PlatformUserPrincipal principal) {
        if (!isAdmin(principal)) {
            throw forbidden("ROLE_NOT_ALLOWED", "仅系统管理员可执行该操作");
        }
    }

    public void requireAdminOrTeacher(PlatformUserPrincipal principal) {
        if (!isAdmin(principal) && !isTeacher(principal)) {
            throw forbidden("ROLE_NOT_ALLOWED", "仅管理员或教师可执行该操作");
        }
    }

    public PlatformClassScope classScope(PlatformUserPrincipal principal) {
        if (principal == null) {
            return new PlatformClassScope(false, List.of());
        }
        String accountId = String.valueOf(principal.getAccountId());
        if (isAdmin(principal)) {
            return new PlatformClassScope(true, scopeMapper.findAllActiveClassIds());
        }
        if (isTeacher(principal)) {
            return new PlatformClassScope(false, scopeMapper.findTeacherClassIds(accountId));
        }
        if (isStudent(principal)) {
            Long classId = scopeMapper.findStudentClassId(accountId);
            return new PlatformClassScope(false, classId == null ? List.of() : List.of(classId));
        }
        return new PlatformClassScope(false, List.of());
    }

    public boolean canAccessClass(PlatformUserPrincipal principal, Long classId) {
        return classScope(principal).covers(classId);
    }

    public void requireClassAccess(PlatformUserPrincipal principal, Long classId) {
        if (!canAccessClass(principal, classId)) {
            throw forbidden("NOT_CLASS_SCOPE", "无权访问该班级的数据");
        }
    }

    public void requireClassExists(Long classId) {
        if (classId == null || scopeMapper.countActiveClass(classId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "CLASS_NOT_FOUND", "未找到该班级");
        }
    }

    public void requireSessionForClass(Long sessionId, Long classId) {
        if (sessionId == null || classId == null || scopeMapper.countSessionForClass(sessionId, classId) == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "该场次不存在或不属于所选班级");
        }
    }

    /** 管理员可查看全部班级；教师/学生只返回其活动角色范围内的班级编号。 */
    public List<Long> accessibleClassIds(PlatformUserPrincipal principal) {
        PlatformClassScope scope = classScope(principal);
        if (!scope.allClasses()) {
            return scope.classIds();
        }
        List<Long> all = new ArrayList<>(scope.classIds());
        return all;
    }

    private static ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }
}
