package com.zxcampus.teaching.support;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 当前会话身份到教学域编号的解析与范围校验。
 * 教师档案、学生档案由甲01/甲02 建档并绑定账号；任课班级暂以班主任判定，
 * 待甲04 分工表与丁02 班级数据范围接入后替换此处的临时规则。
 */
@Component
public class TeachingAccess {

    private static final String ROLE_TEACHER = "TEACHER";
    private static final String ROLE_STUDENT = "STUDENT";
    private static final String ROLE_ADMIN = "ADMIN";

    private final AcademicLookupMapper academicLookup;

    public TeachingAccess(AcademicLookupMapper academicLookup) {
        this.academicLookup = academicLookup;
    }

    public boolean isAdmin(PlatformUserPrincipal principal) {
        return principal != null && principal.getRoleCodes().contains(ROLE_ADMIN);
    }

    public boolean isTeacher(PlatformUserPrincipal principal) {
        return principal != null && principal.getRoleCodes().contains(ROLE_TEACHER);
    }

    public boolean isStudent(PlatformUserPrincipal principal) {
        return principal != null && principal.getRoleCodes().contains(ROLE_STUDENT);
    }

    /** 教师接口：必须是教师角色且已绑定教师档案，返回甲01 的教师编号。 */
    public Long requireTeacher(PlatformUserPrincipal principal) {
        if (!isTeacher(principal)) {
            throw forbidden("ROLE_NOT_ALLOWED", "仅教师可执行该操作");
        }
        Long teacherId = academicLookup.findTeacherIdByAccountId(String.valueOf(principal.getAccountId()));
        if (teacherId == null) {
            throw forbidden("TEACHER_PROFILE_NOT_BOUND", "当前账号未绑定教师档案，请联系管理员");
        }
        return teacherId;
    }

    /** 学生接口：必须是学生角色且已绑定学生档案，返回甲02 的学生编号与当前班级。 */
    public StudentIdentity requireStudent(PlatformUserPrincipal principal) {
        if (!isStudent(principal)) {
            throw forbidden("ROLE_NOT_ALLOWED", "仅学生可执行该操作");
        }
        Long studentId = academicLookup.findStudentIdByAccountId(String.valueOf(principal.getAccountId()));
        if (studentId == null) {
            throw forbidden("STUDENT_PROFILE_NOT_BOUND", "当前账号未绑定学生档案，请联系管理员");
        }
        return new StudentIdentity(studentId, academicLookup.findStudentClassId(studentId));
    }

    /** 班级责任校验：当前规则取班主任，越班或非本班教师返回 403。 */
    public void requireClassTeacher(Long classId, Long teacherId) {
        Long headTeacherId = academicLookup.findClassHeadTeacherId(classId);
        if (headTeacherId == null) {
            throw forbidden("CLASS_TEACHER_NOT_ASSIGNED", "该班级尚未指定负责教师，无法操作");
        }
        if (!headTeacherId.equals(teacherId)) {
            throw forbidden("NOT_CLASS_TEACHER", "无权操作其他班级的授课与作业");
        }
    }

    public static ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }

    public record StudentIdentity(Long studentId, Long classId) {
    }
}
