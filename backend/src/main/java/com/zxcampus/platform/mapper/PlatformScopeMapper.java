package com.zxcampus.platform.mapper;

import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 平台读取教学域的公开编号，用于计算当前身份可访问的班级范围。
 * 甲04 教师分工表合入后，把教师班级查询改为读取分工表；D2 暂按班主任判定。
 */
@Mapper
public interface PlatformScopeMapper {

    @Select("SELECT id FROM academic_class WHERE status = 'ACTIVE' ORDER BY id")
    List<Long> findAllActiveClassIds();

    @Select("SELECT COUNT(*) FROM academic_class WHERE id = #{classId} AND status = 'ACTIVE'")
    int countActiveClass(@Param("classId") Long classId);

    @Select("""
            SELECT c.id
            FROM academic_class c
            JOIN academic_teacher t ON t.id = c.head_teacher_id
            WHERE t.account_id = #{accountId}
              AND c.status = 'ACTIVE'
            ORDER BY c.id
            """)
    List<Long> findTeacherClassIds(@Param("accountId") String accountId);

    @Select("SELECT class_id FROM academic_student WHERE account_id = #{accountId}")
    Long findStudentClassId(@Param("accountId") String accountId);
}
