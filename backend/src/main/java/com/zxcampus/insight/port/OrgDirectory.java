package com.zxcampus.insight.port;

import java.time.LocalDate;
import java.util.Map;

/**
 * 丙01 · A16 改进待办维度解析用的主数据快照（只读）。
 * 数据来自甲侧公开查询服务：班级、课程版本、老师、学生与排课场次；
 * 用于把丙02 改进任务的教学档案入口（scopeType + scopeRef）解析为班级/课程，并展示名称。
 */
public record OrgDirectory(
        Map<String, ClassInfo> classes,
        Map<String, CourseInfo> courses,
        Map<String, TeacherInfo> teachers,
        Map<String, SessionInfo> sessions,
        Map<String, StudentInfo> students) {

    public record ClassInfo(String classId, String name, String courseVersionId) {
    }

    public record CourseInfo(String courseVersionId, String name) {
    }

    public record TeacherInfo(String teacherId, String name) {
    }

    public record SessionInfo(String sessionId, String classId, LocalDate sessionDate) {
    }

    public record StudentInfo(String studentId, String name, String classId) {
    }
}
