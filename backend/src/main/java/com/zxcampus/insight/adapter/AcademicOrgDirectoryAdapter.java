package com.zxcampus.insight.adapter;

import com.zxcampus.academic.dto.ClassView;
import com.zxcampus.academic.dto.CourseVersionView;
import com.zxcampus.academic.dto.SessionView;
import com.zxcampus.academic.dto.StudentView;
import com.zxcampus.academic.dto.TeacherView;
import com.zxcampus.academic.service.AcademicCourseService;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.academic.service.AcademicScheduleService;
import com.zxcampus.insight.port.OrgDirectory;
import com.zxcampus.insight.port.OrgDirectoryPort;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 通过甲侧公开服务（AcademicDirectoryService / AcademicCourseService / AcademicScheduleService）
 * 读取班级、课程版本、老师、学生与排课场次快照，不直连甲侧数据表。
 */
@Component
public class AcademicOrgDirectoryAdapter implements OrgDirectoryPort {

    private final AcademicDirectoryService directoryService;
    private final AcademicCourseService courseService;
    private final AcademicScheduleService scheduleService;

    public AcademicOrgDirectoryAdapter(
            AcademicDirectoryService directoryService,
            AcademicCourseService courseService,
            AcademicScheduleService scheduleService) {
        this.directoryService = directoryService;
        this.courseService = courseService;
        this.scheduleService = scheduleService;
    }

    @Override
    public OrgDirectory load() {
        Map<String, OrgDirectory.ClassInfo> classes = new LinkedHashMap<>();
        for (ClassView view : directoryService.listClasses()) {
            classes.put(view.classId(),
                    new OrgDirectory.ClassInfo(view.classId(), view.name(), view.courseVersionId()));
        }
        Map<String, OrgDirectory.CourseInfo> courses = new LinkedHashMap<>();
        for (CourseVersionView view : courseService.listCourseVersions()) {
            courses.put(view.courseVersionId(),
                    new OrgDirectory.CourseInfo(view.courseVersionId(), view.name()));
        }
        Map<String, OrgDirectory.TeacherInfo> teachers = new LinkedHashMap<>();
        for (TeacherView view : directoryService.listTeachers()) {
            teachers.put(view.teacherId(), new OrgDirectory.TeacherInfo(view.teacherId(), view.name()));
        }
        Map<String, OrgDirectory.SessionInfo> sessions = new LinkedHashMap<>();
        for (SessionView view : scheduleService.listSessions(null)) {
            sessions.put(view.sessionId(),
                    new OrgDirectory.SessionInfo(view.sessionId(), view.classId(), view.sessionDate()));
        }
        Map<String, OrgDirectory.StudentInfo> students = new LinkedHashMap<>();
        for (StudentView view : directoryService.listStudents()) {
            students.put(view.studentId(),
                    new OrgDirectory.StudentInfo(view.studentId(), view.name(), view.classId()));
        }
        return new OrgDirectory(classes, courses, teachers, sessions, students);
    }
}
