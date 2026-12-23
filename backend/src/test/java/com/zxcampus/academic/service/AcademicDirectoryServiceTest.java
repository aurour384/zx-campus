package com.zxcampus.academic.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.zxcampus.academic.dto.AccountBindingRequest;
import com.zxcampus.academic.dto.ClassAssignmentRequest;
import com.zxcampus.academic.dto.ClassRequest;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class AcademicDirectoryServiceTest {

    @Mock
    private TeacherMapper teacherMapper;

    @Mock
    private ClassMapper classMapper;

    @Mock
    private StudentMapper studentMapper;

    private AcademicDirectoryService service;

    @BeforeEach
    void setUp() {
        service = new AcademicDirectoryService(teacherMapper, classMapper, studentMapper);
    }

    @Test
    void duplicateEmployeeNoIsRejectedWith409() {
        when(teacherMapper.selectCount(any())).thenReturn(1L);
        TeacherRequest request = new TeacherRequest("T2001", "张豪", null, null, null, null, null);

        assertThatThrownBy(() -> service.createTeacher(request))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
        verify(teacherMapper, never()).insert(any(TeacherEntity.class));
    }

    @Test
    void sameNameDifferentEmployeeNoCreatesDistinctTeacher() {
        when(teacherMapper.selectCount(any())).thenReturn(0L);
        when(teacherMapper.insert(any(TeacherEntity.class))).thenReturn(1);

        TeacherView view = service.createTeacher(new TeacherRequest("T2002", "张豪", null, null, null, null, null));

        assertThat(view.employeeNo()).isEqualTo("T2002");
        assertThat(view.name()).isEqualTo("张豪");
    }

    @Test
    void unassignedStudentIsMarkedAndCanBeAssignedLater() {
        when(studentMapper.selectCount(any())).thenReturn(0L);
        when(studentMapper.insert(any(StudentEntity.class))).thenReturn(1);
        StudentView created = service.createStudent(new StudentRequest("S3001", "陈思宁", null, null, null, null, null));
        assertThat(created.unassigned()).isTrue();
        assertThat(created.classId()).isNull();

        StudentEntity stored = new StudentEntity();
        stored.setId(3001L);
        stored.setStudentNo("S3001");
        stored.setName("陈思宁");
        stored.setStatus("ACTIVE");
        when(studentMapper.selectById(3001L)).thenReturn(stored);
        when(classMapper.selectById(1001L)).thenReturn(sampleClass());
        when(studentMapper.updateById(any(StudentEntity.class))).thenReturn(1);

        StudentView assigned = service.assignStudentClass("3001", new ClassAssignmentRequest("1001"));
        assertThat(assigned.classId()).isEqualTo("1001");
        assertThat(assigned.unassigned()).isFalse();
    }

    @Test
    void rosterReturnsClassHeadTeacherAndStudents() {
        when(classMapper.selectById(1001L)).thenReturn(sampleClass());
        TeacherEntity head = new TeacherEntity();
        head.setId(2001L);
        head.setEmployeeNo("T2001");
        head.setName("张豪");
        head.setStatus("ACTIVE");
        when(teacherMapper.selectById(2001L)).thenReturn(head);
        StudentEntity student = new StudentEntity();
        student.setId(3001L);
        student.setStudentNo("S3001");
        student.setName("陈思宁");
        student.setClassId(1001L);
        student.setStatus("ACTIVE");
        when(studentMapper.selectList(any())).thenReturn(java.util.List.of(student));

        RosterView roster = service.getRoster("1001");

        assertThat(roster.classInfo().classId()).isEqualTo("1001");
        assertThat(roster.headTeacher().teacherId()).isEqualTo("2001");
        assertThat(roster.students()).hasSize(1);
        assertThat(roster.students().getFirst().classId()).isEqualTo("1001");
    }

    @Test
    void createClassRejectsUnknownHeadTeacher() {
        when(classMapper.selectCount(any())).thenReturn(0L);
        when(teacherMapper.selectById(2009L)).thenReturn(null);

        assertThatThrownBy(() -> service.createClass(new ClassRequest("ZX-2026-C", "3班", "2009", "4001")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(classMapper, never()).insert(any(ClassEntity.class));
    }

    @Test
    void concurrentDuplicateEmployeeNoReturns409InsteadOf500() {
        when(teacherMapper.selectCount(any())).thenReturn(0L);
        when(teacherMapper.insert(any(TeacherEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'T2001' for key 'academic_teacher.uk_teacher_employee_no'"));

        assertThatThrownBy(() -> service.createTeacher(new TeacherRequest("T2001", "张豪", null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("DUPLICATE_EMPLOYEE_NO");
                });
    }

    @Test
    void concurrentDuplicateClassCodeReturns409() {
        when(classMapper.selectCount(any())).thenReturn(0L);
        when(classMapper.insert(any(ClassEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'ZX-2026-A' for key 'academic_class.uk_class_code'"));

        assertThatThrownBy(() -> service.createClass(new ClassRequest("ZX-2026-A", "1班", null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("DUPLICATE_CLASS_CODE");
                });
    }

    @Test
    void concurrentDuplicateStudentNoReturns409() {
        when(studentMapper.selectCount(any())).thenReturn(0L);
        when(studentMapper.insert(any(StudentEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry 'S3001' for key 'academic_student.uk_student_student_no'"));

        assertThatThrownBy(() -> service.createStudent(new StudentRequest("S3001", "陈思宁", null, null, null, null, null)))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("DUPLICATE_STUDENT_NO");
                });
    }

    @Test
    void concurrentDuplicateAccountBindingReturns409() {
        TeacherEntity teacher = new TeacherEntity();
        teacher.setId(2001L);
        teacher.setEmployeeNo("T2001");
        teacher.setName("张豪");
        when(teacherMapper.selectById(2001L)).thenReturn(teacher);
        when(teacherMapper.selectCount(any())).thenReturn(0L);
        when(teacherMapper.updateById(any(TeacherEntity.class)))
                .thenThrow(new DuplicateKeyException("Duplicate entry '3001' for key 'academic_teacher.uk_teacher_account_id'"));

        assertThatThrownBy(() -> service.bindTeacherAccount("2001", new AccountBindingRequest("3001")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("ACCOUNT_ALREADY_BOUND");
                });
    }

    private static ClassEntity sampleClass() {
        ClassEntity entity = new ClassEntity();
        entity.setId(1001L);
        entity.setClassCode("ZX-2026-A");
        entity.setName("知行课堂-2026春-软件1班");
        entity.setHeadTeacherId(2001L);
        entity.setCourseVersionId(4001L);
        entity.setStatus("ACTIVE");
        return entity;
    }
}
