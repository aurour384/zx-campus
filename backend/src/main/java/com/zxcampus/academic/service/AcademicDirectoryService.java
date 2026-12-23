package com.zxcampus.academic.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zxcampus.academic.dto.AccountBindingRequest;
import com.zxcampus.academic.dto.ClassAssignmentRequest;
import com.zxcampus.academic.dto.ClassRequest;
import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.RosterView;
import com.zxcampus.academic.dto.StudentRequest;
import com.zxcampus.academic.dto.StudentView;
import com.zxcampus.academic.dto.TeacherRequest;
import com.zxcampus.academic.dto.TeacherView;
import com.zxcampus.academic.entity.ClassEntity;
import com.zxcampus.academic.entity.StudentEntity;
import com.zxcampus.academic.entity.TeacherEntity;
import com.zxcampus.academic.mapper.ClassMapper;
import com.zxcampus.academic.mapper.StudentMapper;
import com.zxcampus.academic.mapper.TeacherMapper;
import com.zxcampus.common.api.ApiException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 甲01 / 甲02：教师建档、学生建档、建班与班级名册。
 * 账号与权限由丁02 提供，本服务只保存 accountId 绑定字段，不创建登录账号或判定数据范围。
 */
@Service
public class AcademicDirectoryService {

    private final TeacherMapper teacherMapper;
    private final ClassMapper classMapper;
    private final StudentMapper studentMapper;

    public AcademicDirectoryService(TeacherMapper teacherMapper, ClassMapper classMapper, StudentMapper studentMapper) {
        this.teacherMapper = teacherMapper;
        this.classMapper = classMapper;
        this.studentMapper = studentMapper;
    }

    public List<TeacherView> listTeachers() {
        return teacherMapper.selectList(Wrappers.lambdaQuery(TeacherEntity.class).orderByAsc(TeacherEntity::getEmployeeNo))
                .stream()
                .map(AcademicDirectoryService::toTeacherView)
                .toList();
    }

    @Transactional
    public TeacherView createTeacher(TeacherRequest request) {
        String employeeNo = request.employeeNo().trim();
        if (teacherMapper.selectCount(Wrappers.lambdaQuery(TeacherEntity.class)
                .eq(TeacherEntity::getEmployeeNo, employeeNo)) > 0) {
            throw conflict("DUPLICATE_EMPLOYEE_NO", "工号已存在，请以工号区分同名教师");
        }
        String accountId = blankToNull(request.accountId());
        if (accountId != null) {
            ensureAccountAvailable(accountId, "该账号已绑定其他教师档案");
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        TeacherEntity entity = new TeacherEntity();
        entity.setEmployeeNo(employeeNo);
        entity.setName(request.name().trim());
        entity.setAccountId(accountId);
        entity.setTeachingDirection(blankToNull(request.teachingDirection()));
        entity.setQualification(blankToNull(request.qualification()));
        entity.setPhone(blankToNull(request.phone()));
        entity.setEmail(blankToNull(request.email()));
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            teacherMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateConflict(ex, "DUPLICATE_EMPLOYEE_NO", "工号已存在，请以工号区分同名教师");
        }
        return toTeacherView(entity);
    }

    @Transactional
    public TeacherView bindTeacherAccount(String teacherId, AccountBindingRequest request) {
        TeacherEntity teacher = requireTeacher(parseId(teacherId, "teacherId"));
        String accountId = request.accountId().trim();
        ensureAccountAvailable(accountId, "该账号已绑定其他教师档案");
        teacher.setAccountId(accountId);
        teacher.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        try {
            teacherMapper.updateById(teacher);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateConflict(ex, "ACCOUNT_ALREADY_BOUND", "该账号已绑定其他教师档案");
        }
        return toTeacherView(teacher);
    }

    public List<ClassView> listClasses() {
        return classMapper.selectList(Wrappers.lambdaQuery(ClassEntity.class).orderByAsc(ClassEntity::getClassCode))
                .stream()
                .map(AcademicDirectoryService::toClassView)
                .toList();
    }

    @Transactional
    public ClassView createClass(ClassRequest request) {
        String classCode = request.classCode().trim();
        if (classMapper.selectCount(Wrappers.lambdaQuery(ClassEntity.class)
                .eq(ClassEntity::getClassCode, classCode)) > 0) {
            throw conflict("DUPLICATE_CLASS_CODE", "班级编码已存在");
        }
        Long headTeacherId = parseId(request.headTeacherId(), "headTeacherId");
        if (headTeacherId != null) {
            requireTeacher(headTeacherId);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        ClassEntity entity = new ClassEntity();
        entity.setClassCode(classCode);
        entity.setName(request.name().trim());
        entity.setHeadTeacherId(headTeacherId);
        entity.setCourseVersionId(parseId(request.courseVersionId(), "courseVersionId"));
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            classMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateConflict(ex, "DUPLICATE_CLASS_CODE", "班级编码已存在");
        }
        return toClassView(entity);
    }

    public RosterView getRoster(String classId) {
        ClassEntity classEntity = requireClass(parseId(classId, "classId"));
        TeacherView headTeacher = classEntity.getHeadTeacherId() == null
                ? null
                : toTeacherView(requireTeacher(classEntity.getHeadTeacherId()));
        List<StudentView> students = studentMapper.selectList(Wrappers.lambdaQuery(StudentEntity.class)
                        .eq(StudentEntity::getClassId, classEntity.getId())
                        .orderByAsc(StudentEntity::getStudentNo))
                .stream()
                .map(AcademicDirectoryService::toStudentView)
                .toList();
        return new RosterView(toClassView(classEntity), headTeacher, students);
    }

    public List<StudentView> listStudents() {
        return studentMapper.selectList(Wrappers.lambdaQuery(StudentEntity.class).orderByAsc(StudentEntity::getStudentNo))
                .stream()
                .map(AcademicDirectoryService::toStudentView)
                .toList();
    }

    public List<StudentView> listUnassignedStudents() {
        return studentMapper.selectList(Wrappers.lambdaQuery(StudentEntity.class)
                        .isNull(StudentEntity::getClassId)
                        .orderByAsc(StudentEntity::getStudentNo))
                .stream()
                .map(AcademicDirectoryService::toStudentView)
                .toList();
    }

    @Transactional
    public StudentView createStudent(StudentRequest request) {
        String studentNo = request.studentNo().trim();
        if (studentMapper.selectCount(Wrappers.lambdaQuery(StudentEntity.class)
                .eq(StudentEntity::getStudentNo, studentNo)) > 0) {
            throw conflict("DUPLICATE_STUDENT_NO", "学号已存在");
        }
        String accountId = blankToNull(request.accountId());
        if (accountId != null) {
            ensureStudentAccountAvailable(accountId);
        }
        Long classId = parseId(request.classId(), "classId");
        if (classId != null) {
            requireClass(classId);
        }
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);
        StudentEntity entity = new StudentEntity();
        entity.setStudentNo(studentNo);
        entity.setName(request.name().trim());
        entity.setMajor(blankToNull(request.major()));
        entity.setPhone(blankToNull(request.phone()));
        entity.setEmail(blankToNull(request.email()));
        entity.setAccountId(accountId);
        entity.setClassId(classId);
        entity.setStatus("ACTIVE");
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            studentMapper.insert(entity);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateConflict(ex, "DUPLICATE_STUDENT_NO", "学号已存在");
        }
        return toStudentView(entity);
    }

    /** 分班与转班只更新当前 class_id，不改写原授课、提交与审核记录。 */
    @Transactional
    public StudentView assignStudentClass(String studentId, ClassAssignmentRequest request) {
        StudentEntity student = requireStudent(parseId(studentId, "studentId"));
        Long classId = parseId(request.classId(), "classId");
        if (classId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "classId 不能为空");
        }
        requireClass(classId);
        student.setClassId(classId);
        student.setUpdatedAt(LocalDateTime.now(ZoneOffset.UTC));
        studentMapper.updateById(student);
        return toStudentView(student);
    }

    private void ensureAccountAvailable(String accountId, String message) {
        if (teacherMapper.selectCount(Wrappers.lambdaQuery(TeacherEntity.class)
                .eq(TeacherEntity::getAccountId, accountId)) > 0) {
            throw conflict("ACCOUNT_ALREADY_BOUND", message);
        }
        ensureStudentAccountAvailable(accountId);
    }

    private void ensureStudentAccountAvailable(String accountId) {
        if (studentMapper.selectCount(Wrappers.lambdaQuery(StudentEntity.class)
                .eq(StudentEntity::getAccountId, accountId)) > 0) {
            throw conflict("ACCOUNT_ALREADY_BOUND", "该账号已绑定其他学生档案");
        }
    }

    private TeacherEntity requireTeacher(Long teacherId) {
        TeacherEntity entity = teacherMapper.selectById(teacherId);
        if (entity == null) {
            throw ApiException.notFound("TEACHER_NOT_FOUND", "未找到该教师");
        }
        return entity;
    }

    private ClassEntity requireClass(Long classId) {
        ClassEntity entity = classMapper.selectById(classId);
        if (entity == null) {
            throw ApiException.notFound("CLASS_NOT_FOUND", "未找到该班级");
        }
        return entity;
    }

    private StudentEntity requireStudent(Long studentId) {
        StudentEntity entity = studentMapper.selectById(studentId);
        if (entity == null) {
            throw ApiException.notFound("STUDENT_NOT_FOUND", "未找到该学生");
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

    /** 兜住 selectCount 与 insert/update 之间的并发唯一键冲突，避免对外暴露 500。 */
    private static ApiException duplicateConflict(
            DataIntegrityViolationException ex, String code, String message) {
        Throwable cause = ex.getMostSpecificCause();
        String detail = cause == null ? "" : String.valueOf(cause.getMessage());
        if (detail.contains("uk_teacher_account_id") || detail.contains("uk_student_account_id")) {
            return conflict("ACCOUNT_ALREADY_BOUND", "该账号已绑定其他档案");
        }
        if (detail.contains("fk_student_class")) {
            return ApiException.badRequest("VALIDATION_ERROR", "所选班级不存在");
        }
        return conflict(code, message);
    }

    private static TeacherView toTeacherView(TeacherEntity entity) {
        return new TeacherView(
                String.valueOf(entity.getId()), entity.getEmployeeNo(), entity.getName(),
                entity.getAccountId(), entity.getTeachingDirection(), entity.getQualification(),
                entity.getPhone(), entity.getEmail(), entity.getStatus());
    }

    private static ClassView toClassView(ClassEntity entity) {
        return new ClassView(
                String.valueOf(entity.getId()), entity.getClassCode(), entity.getName(),
                entity.getHeadTeacherId() == null ? null : String.valueOf(entity.getHeadTeacherId()),
                entity.getCourseVersionId() == null ? null : String.valueOf(entity.getCourseVersionId()),
                entity.getStatus());
    }

    private static StudentView toStudentView(StudentEntity entity) {
        return new StudentView(
                String.valueOf(entity.getId()), entity.getStudentNo(), entity.getName(),
                entity.getMajor(), entity.getPhone(), entity.getEmail(), entity.getAccountId(),
                entity.getClassId() == null ? null : String.valueOf(entity.getClassId()),
                entity.getStatus(), entity.getClassId() == null);
    }
}
