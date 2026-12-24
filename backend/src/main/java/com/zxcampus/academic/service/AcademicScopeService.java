package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.SessionEntity;
import com.zxcampus.academic.entity.StudentEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.entity.TeachingAssignmentEntity;
import com.zxcampus.academic.entity.TrainingPlanEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.SessionMapper;
import com.zxcampus.academic.mapper.StudentMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.academic.mapper.TeachingAssignmentMapper;
import com.zxcampus.academic.mapper.TrainingPlanMapper;
import com.zxcampus.common.api.ApiException;
import com.zxcampus.platform.security.PlatformUserPrincipal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * 按当前登录账号的实际分工过滤教务只读数据（甲04 分工 + 排课场次）。
 * 管理员不限制；一次操作只取当前活动角色，不拼接多角色权限，也不以班主任身份替代任课分工。
 */
@Service
public class AcademicScopeService {

    private final TeacherMapper teacherMapper;
    private final StudentMapper studentMapper;
    private final ClassMapper classMapper;
    private final TrainingPlanMapper planMapper;
    private final TeachingAssignmentMapper assignmentMapper;
    private final SessionMapper sessionMapper;
    private final AcademicDirectoryService directoryService;

    public AcademicScopeService(
            TeacherMapper teacherMapper,
            StudentMapper studentMapper,
            ClassMapper classMapper,
            TrainingPlanMapper planMapper,
            TeachingAssignmentMapper assignmentMapper,
            SessionMapper sessionMapper,
            AcademicDirectoryService directoryService) {
        this.teacherMapper = teacherMapper;
        this.studentMapper = studentMapper;
        this.classMapper = classMapper;
        this.planMapper = planMapper;
        this.assignmentMapper = assignmentMapper;
        this.sessionMapper = sessionMapper;
        this.directoryService = directoryService;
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
        if (principal == null || principal.getAccountId() == null) {
            return Set.of();
        }
        List<String> roles = principal.getRoleCodes();
        if (roles.contains("ADMIN")) {
            return null;
        }
        String accountId = String.valueOf(principal.getAccountId());
        if (roles.contains("TEACHER")) {
            TeacherEntity teacher = teacherMapper.selectOne(Wrappers.lambdaQuery(TeacherEntity.class)
                    .eq(TeacherEntity::getAccountId, accountId));
            if (teacher == null || !"ACTIVE".equals(teacher.getStatus())) {
                return Set.of();
            }
            Set<Long> ids = new HashSet<>();
            assignmentMapper.selectList(Wrappers.lambdaQuery(TeachingAssignmentEntity.class)
                            .eq(TeachingAssignmentEntity::getTeacherId, teacher.getId())
                            .eq(TeachingAssignmentEntity::getStatus, "ACTIVE"))
                    .forEach(assignment -> {
                        if (assignment.getTrainingPlanId() != null) {
                            TrainingPlanEntity plan = planMapper.selectById(assignment.getTrainingPlanId());
                            if (plan != null && plan.getClassId() != null) {
                                ids.add(plan.getClassId());
                            }
                        }
                    });
            sessionMapper.selectList(Wrappers.lambdaQuery(SessionEntity.class)
                            .eq(SessionEntity::getTeacherId, teacher.getId()))
                    .forEach(session -> {
                        if (session.getClassId() != null) {
                            ids.add(session.getClassId());
                        }
                    });
            return ids;
        }
        if (roles.contains("STUDENT")) {
            StudentEntity student = studentMapper.selectOne(Wrappers.lambdaQuery(StudentEntity.class)
                    .eq(StudentEntity::getAccountId, accountId));
            if (student == null || !"ACTIVE".equals(student.getStatus()) || student.getClassId() == null) {
                return Set.of();
            }
            return Set.of(student.getClassId());
        }
        return Set.of();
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
