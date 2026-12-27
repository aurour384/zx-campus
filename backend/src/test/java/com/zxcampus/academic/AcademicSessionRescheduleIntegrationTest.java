package com.zxcampus.academic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 甲04（D2）调课留痕：真实 MySQL + 真实登录会话下验证
 * 「调课保留原时间、原教室、原因与操作人」「已授场次不可调课且不留痕」。
 * 只在显式指定测试库时执行（ZX_TEACHING_IT=true），避免误连开发库。
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ZX_TEACHING_IT", matches = "true")
class AcademicSessionRescheduleIntegrationTest {

    private static final String SAMPLE_PASSWORD = "Zx@12345";
    private static final long ADMIN_ID = 9811L;
    private static final long CLASS_ID = 3001L;
    private static final long TEACHER_ID = 3101L;
    private static final long VERSION_ID = 9401L;
    private static final long ITEM_ID = 9402L;
    private static final long PLAN_ID = 5501L;
    private static final long SESSION_ID = 5901L;
    private static final long FINISHED_SESSION_ID = 5902L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession admin;

    @BeforeEach
    void resetAndSeed() throws Exception {
        jdbcTemplate.update("DELETE FROM academic_session_reschedule WHERE session_id IN (?, ?)", SESSION_ID, FINISHED_SESSION_ID);
        jdbcTemplate.update("DELETE FROM academic_session WHERE id IN (?, ?)", SESSION_ID, FINISHED_SESSION_ID);
        jdbcTemplate.update("DELETE FROM academic_training_plan WHERE id = ?", PLAN_ID);
        jdbcTemplate.update("DELETE FROM academic_course_outline_item WHERE course_version_id = ?", VERSION_ID);
        jdbcTemplate.update("DELETE FROM academic_course_version WHERE id = ?", VERSION_ID);
        jdbcTemplate.update("DELETE FROM academic_class WHERE id = ?", CLASS_ID);
        jdbcTemplate.update("DELETE FROM academic_teacher WHERE id = ?", TEACHER_ID);
        jdbcTemplate.update("DELETE FROM platform_account WHERE id = ?", ADMIN_ID);

        jdbcTemplate.update("""
                INSERT INTO platform_account (id, username, password_hash, display_name, status)
                VALUES (?, 'sessadmin', ?, '调课验证管理员', 'ACTIVE')
                """, ADMIN_ID, passwordEncoder.encode(SAMPLE_PASSWORD));
        jdbcTemplate.update("""
                INSERT IGNORE INTO platform_account_role (account_id, role_id)
                SELECT ?, id FROM platform_role WHERE code = 'ADMIN'
                """, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_teacher (id, employee_no, name, account_id, teaching_direction, qualification, status, created_at, updated_at)
                VALUES (?, 'RS-T1', '调课验证教师', NULL, 'Java', '讲师', 'ACTIVE', NOW(3), NOW(3))
                """, TEACHER_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_course_version (id, version_code, name, status, published_at, created_at, updated_at)
                VALUES (?, '9401-v1', '调课验证课程', 'PUBLISHED', NOW(3), NOW(3), NOW(3))
                """, VERSION_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_course_outline_item
                    (id, course_version_id, parent_id, level, name, standard_hours, sort_order, status, ai_reviewed, created_at, updated_at)
                VALUES (?, ?, NULL, 'LESSON', '调课验证课时', 2, 1, 'ACTIVE', 1, NOW(3), NOW(3))
                """, ITEM_ID, VERSION_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_class (id, class_code, name, head_teacher_id, course_version_id, status, created_at, updated_at)
                VALUES (?, 'ZX-2026-RS', '调课验证班', ?, ?, 'ACTIVE', NOW(3), NOW(3))
                """, CLASS_ID, TEACHER_ID, VERSION_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_training_plan (id, class_id, course_version_id, name, status, created_at, updated_at)
                VALUES (?, ?, ?, '调课验证计划', 'ACTIVE', NOW(3), NOW(3))
                """, PLAN_ID, CLASS_ID, VERSION_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_session
                    (id, training_plan_id, class_id, teacher_id, outline_item_id, classroom, session_date,
                     start_time, end_time, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'A101', '2026-12-26', '09:00:00', '10:00:00', 'SCHEDULED', NOW(3), NOW(3))
                """, SESSION_ID, PLAN_ID, CLASS_ID, TEACHER_ID, ITEM_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_session
                    (id, training_plan_id, class_id, teacher_id, outline_item_id, classroom, session_date,
                     start_time, end_time, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'A101', '2026-12-26', '14:00:00', '15:00:00', 'COMPLETED', NOW(3), NOW(3))
                """, FINISHED_SESSION_ID, PLAN_ID, CLASS_ID, TEACHER_ID, ITEM_ID);

        admin = login("sessadmin");
    }

    @Test
    void rescheduleKeepsOriginalTimeClassroomReasonAndOperator() throws Exception {
        mockMvc.perform(post("/api/v1/academic/sessions/" + SESSION_ID + "/reschedule")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classroom":"B202","sessionDate":"2026-12-27","startTime":"14:00","endTime":"15:00",
                                 "reason":"教师临时请假"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classroom").value("B202"))
                .andExpect(jsonPath("$.sessionDate").value("2026-12-27"));

        String historyJson = mockMvc.perform(get("/api/v1/academic/sessions/" + SESSION_ID + "/reschedules")
                        .session(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> reasons = JsonPath.read(historyJson, "$[*].reason");
        assertThat(reasons).containsExactly("教师临时请假");
        assertThat((String) JsonPath.read(historyJson, "$[0].oldSessionDate")).isEqualTo("2026-12-26");
        assertThat((String) JsonPath.read(historyJson, "$[0].oldStartTime")).isEqualTo("09:00:00");
        assertThat((String) JsonPath.read(historyJson, "$[0].oldClassroom")).isEqualTo("A101");
        assertThat((String) JsonPath.read(historyJson, "$[0].newClassroom")).isEqualTo("B202");
        assertThat((String) JsonPath.read(historyJson, "$[0].operator")).isEqualTo("sessadmin");
    }

    @Test
    void finishedSessionCannotBeRescheduledAndKeepsNoRecord() throws Exception {
        mockMvc.perform(post("/api/v1/academic/sessions/" + FINISHED_SESSION_ID + "/reschedule")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classroom":"B203","sessionDate":"2026-12-28","startTime":"09:00","endTime":"10:00",
                                 "reason":"已授场次不应改写"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_NOT_RESCHEDULABLE"));

        String historyJson = mockMvc.perform(get("/api/v1/academic/sessions/" + FINISHED_SESSION_ID + "/reschedules")
                        .session(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> reasons = JsonPath.read(historyJson, "$[*].reason");
        assertThat(reasons).isEmpty();
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + SAMPLE_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
