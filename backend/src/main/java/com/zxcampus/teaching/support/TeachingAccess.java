package com.zxcampus.teaching.support;

import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import com.zxcampus.platform.service.PlatformAccessService;
import com.zxcampus.teaching.mapper.AcademicLookupMapper;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * 当前会话身份到教学域编号的解析与范围校验。
 * 教师档案、学生档案由甲01/甲02 建档并绑定账号；任课班级改用丁02 平台班级范围
 * （班主任 ∪ 甲04 已生效教学分工，且班级/计划/分工均须有效），不再使用「只认班主任」的临时规则。
 */
@Component
public class TeachingAccess {

    private static final String ROLE_TEACHER = "TEACHER";
    private static final String ROLE_STUDENT = "STUDENT";
    private static final String ROLE_ADMIN = "ADMIN";

    private final AcademicLookupMapper academicLookup;
    private final PlatformAccessService platformAccess;

    public TeachingAccess(AcademicLookupMapper academicLookup, PlatformAccessService platformAccess) {
        this.academicLookup = academicLookup;
        this.platformAccess = platformAccess;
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

    /**
     * 教务/监督只读接口：教师或管理员可用。
     * 管理员看全量（{@link #accessibleClassIds} 返回全部有效班级），教师仍按班主任 ∪ 甲04 已生效分工收窄。
     */
    public void requireTeacherOrAdmin(PlatformUserPrincipal principal) {
        if (!isTeacher(principal) && !isAdmin(principal)) {
            throw forbidden("ROLE_NOT_ALLOWED", "仅教师或管理员可执行该操作");
        }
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

    /** 班级责任校验：范围取丁02 平台班级范围（含甲04 已生效分工），越班返回 403。 */
    public void requireClassTeacher(PlatformUserPrincipal principal, Long classId) {
        if (principal == null || classId == null || !platformAccess.canAccessClass(principal, classId)) {
            throw forbidden("NOT_CLASS_TEACHER", "无权操作该班级的授课与作业（范围：班主任或已生效教学分工）");
        }
    }

    /** 当前账号可见班级：管理员为全部有效班级，教师为班主任 ∪ 甲04 已生效分工。 */
    public List<Long> accessibleClassIds(PlatformUserPrincipal principal) {
        return platformAccess.accessibleClassIds(principal);
    }

    public static ApiException forbidden(String code, String message) {
        return new ApiException(HttpStatus.FORBIDDEN, code, message);
    }

    public record StudentIdentity(Long studentId, Long classId) {
    }
}
