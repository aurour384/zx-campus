package com.zxcampus.platform.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 平台读取教学域的公开编号，用于计算当前身份可访问的班级范围。
 * 教师范围取班主任或甲04 已生效的教学分工（academic_teaching_assignment）。
 */
@Mapper
public interface PlatformScopeMapper {

    @Select("SELECT id FROM academic_class WHERE status = 'ACTIVE' ORDER BY id")
    List<Long> findAllActiveClassIds();

    @Select("SELECT COUNT(*) FROM academic_class WHERE id = #{classId} AND status = 'ACTIVE'")
    int countActiveClass(@Param("classId") Long classId);

    @Select("""
            SELECT DISTINCT class_id FROM (
                SELECT c.id AS class_id
                FROM academic_class c
                JOIN academic_teacher t ON t.id = c.head_teacher_id
                WHERE t.account_id = #{accountId}
                  AND t.status = 'ACTIVE'
                  AND c.status = 'ACTIVE'
                UNION
                SELECT c.id AS class_id
                FROM academic_teaching_assignment a
                JOIN academic_training_plan tp ON tp.id = a.training_plan_id
                JOIN academic_class c ON c.id = tp.class_id
                JOIN academic_teacher t ON t.id = a.teacher_id
                WHERE t.account_id = #{accountId}
                  AND t.status = 'ACTIVE'
                  AND a.status = 'ACTIVE'
                  AND tp.status = 'ACTIVE'
                  AND c.status = 'ACTIVE'
            ) scoped
            ORDER BY class_id
            """)
    List<Long> findTeacherClassIds(@Param("accountId") String accountId);

    @Select("""
            SELECT s.class_id
            FROM academic_student s
            JOIN academic_class c ON c.id = s.class_id
            WHERE s.account_id = #{accountId}
              AND s.status = 'ACTIVE'
              AND c.status = 'ACTIVE'
            """)
    Long findStudentClassId(@Param("accountId") String accountId);

    @Select("""
            SELECT COUNT(*)
            FROM academic_session
            WHERE id = #{sessionId}
              AND class_id = #{classId}
              AND status <> 'CANCELLED'
            """)
    int countSessionForClass(@Param("sessionId") Long sessionId, @Param("classId") Long classId);
}
