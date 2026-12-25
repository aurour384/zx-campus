package com.zxcampus.teaching.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 教学域只读取甲02/甲03/甲04 已落库的编号与班级关系：不建跨模块外键，也不在此写甲的数据。
 * 待丁02 提供班级数据范围、甲04 提供分工后，教师的任课班级改由分工表判定。
 */
@Mapper
public interface AcademicLookupMapper {

    @Select("SELECT id FROM academic_teacher WHERE account_id = #{accountId} AND status = 'ACTIVE' LIMIT 1")
    Long findTeacherIdByAccountId(@Param("accountId") String accountId);

    @Select("SELECT id FROM academic_student WHERE account_id = #{accountId} AND status = 'ACTIVE' LIMIT 1")
    Long findStudentIdByAccountId(@Param("accountId") String accountId);

    @Select("SELECT class_id FROM academic_student WHERE id = #{studentId}")
    Long findStudentClassId(@Param("studentId") Long studentId);

    @Select("SELECT name FROM academic_student WHERE id = #{studentId}")
    String findStudentName(@Param("studentId") Long studentId);

    @Select("SELECT name FROM academic_teacher WHERE id = #{teacherId}")
    String findTeacherName(@Param("teacherId") Long teacherId);

    @Select("SELECT COUNT(*) FROM academic_class WHERE id = #{classId} AND status = 'ACTIVE'")
    Long countClass(@Param("classId") Long classId);

    @Select("SELECT course_version_id FROM academic_class WHERE id = #{classId}")
    Long findClassCourseVersionId(@Param("classId") Long classId);

    @Select("SELECT id FROM academic_student WHERE class_id = #{classId} AND status = 'ACTIVE' ORDER BY student_no")
    List<Long> findStudentIdsByClass(@Param("classId") Long classId);

    @Select("SELECT name FROM academic_class WHERE id = #{classId}")
    String findClassName(@Param("classId") Long classId);

    @Select("SELECT class_id FROM academic_session WHERE id = #{sessionId}")
    Long findSessionClassId(@Param("sessionId") Long sessionId);

    @Select("""
            SELECT o.course_version_id
            FROM academic_session s
            JOIN academic_course_outline_item o ON o.id = s.outline_item_id
            WHERE s.id = #{sessionId}
            """)
    Long findSessionCourseVersionId(@Param("sessionId") Long sessionId);

    @Select("SELECT name FROM academic_course_version WHERE id = #{courseVersionId}")
    String findCourseVersionName(@Param("courseVersionId") Long courseVersionId);
}
