package com.zxcampus.teaching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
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
 * 甲06：备课与资料确认。
 *
 * <p>覆盖：必交清单缺项建议、补齐后送审通过、老师确认归档、确认后再送审产生的迟到建议
 * 不覆盖确认版、送审版/最新版/确认版三份视图分别可查，以及复核提出的两个边界：
 * 本轮没有新建议时详情不回退上一轮旧建议；必交资料不齐时不能确认归档。
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ZX_TEACHING_IT", matches = "true")
class LessonPrepIntegrationTest {

    private static final String SAMPLE_PASSWORD = "Zx@12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetAndSeed() {
        jdbcTemplate.update("DELETE FROM academic_lesson_review");
        jdbcTemplate.update("DELETE FROM academic_lesson_material");
        jdbcTemplate.update("DELETE FROM academic_lesson_prep");
        // 同一共享库内其他教学集成测试可能留下提交数据；按外键顺序先清子表，避免删 assignment_batch_item 时被 FK 拒绝。
        jdbcTemplate.update("DELETE FROM assignment_submission_item");
        jdbcTemplate.update("DELETE FROM submission_review");
        jdbcTemplate.update("DELETE FROM assignment_submission ORDER BY version_no DESC");
        jdbcTemplate.update("DELETE FROM assignment_batch_item");
        jdbcTemplate.update("DELETE FROM assignment_batch_receiver");
        jdbcTemplate.update("DELETE FROM assignment_batch");
        jdbcTemplate.update("DELETE FROM teaching_session_student_status");
        jdbcTemplate.update("DELETE FROM teaching_course_student_progress");
        jdbcTemplate.update("DELETE FROM teaching_session_record");
        jdbcTemplate.update("DELETE FROM academic_teaching_assignment");
        jdbcTemplate.update("DELETE FROM academic_session");
        jdbcTemplate.update("DELETE FROM academic_training_plan");
        jdbcTemplate.update("DELETE FROM academic_student WHERE id IN (3001, 3002)");
        jdbcTemplate.update("DELETE FROM academic_class WHERE id IN (9201)");
        jdbcTemplate.update("DELETE FROM academic_teacher WHERE id IN (2001)");
        jdbcTemplate.update("DELETE FROM platform_account_role WHERE account_id IN (1, 2001)");
        jdbcTemplate.update("DELETE FROM platform_account WHERE id IN (1, 2001)");
        jdbcTemplate.update("DELETE FROM academic_course_version WHERE id IN (9201)");

        jdbcTemplate.update("""
                INSERT INTO academic_course_version (id, version_code, name, status, published_at, created_at, updated_at)
                VALUES (9201, '9201', '旧版课程', 'PUBLISHED', NOW(3), NOW(3), NOW(3))
                """);
        String hash = passwordEncoder.encode(SAMPLE_PASSWORD);
        seedAccount(2001L, "teacher", hash, "张豪", "TEACHER");
        seedAccount(1L, "admin", hash, "平台管理员", "ADMIN");
        jdbcTemplate.update("""
                INSERT INTO academic_teacher (id, employee_no, name, account_id, status, created_at, updated_at)
                VALUES (2001, 'T2001', '张豪', '2001', 'ACTIVE', NOW(3), NOW(3))
                """);
        jdbcTemplate.update("""
                INSERT INTO academic_class
                    (id, class_code, name, head_teacher_id, course_version_id, status, created_at, updated_at)
                VALUES (9201, 'ZX-2026-LP', '软件1班', 2001, 9201, 'ACTIVE', NOW(3), NOW(3))
                """);
    }

    @Test
    void missingSlidesAreReportedAndConfirmationRecordsConfirmedVersion() throws Exception {
        MockHttpSession teacher = login("teacher");

        MvcResult created = mockMvc.perform(post("/api/v1/teaching/lesson-preps")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"9201","title":"第一次备课","requiredTypes":["LESSON_PLAN","SLIDE"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        String prepId = JsonPath.read(created.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
        assertThat(prepId).isNotBlank();

        // 只交教案，缺课件
        upload(teacher, prepId, "LESSON_PLAN", "教案-v1.md", "9001");
        MvcResult submitted = mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        String submitBody = submitted.getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> submitReviews = JsonPath.read(submitBody, "$.reviews[*].content");
        assertThat(submitReviews).anyMatch(content -> content.contains("缺少") && content.contains("课件"));

        // 补齐课件后重新送审：本轮没有新建议，详情应返回空批次（不回退上一轮的「缺少课件」）
        upload(teacher, prepId, "SLIDE", "课件-v1.pptx", "9002");
        MvcResult resubmitted = mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String resubmitBody = resubmitted.getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Object> resubmitReviews = JsonPath.read(resubmitBody, "$.reviews");
        assertThat(resubmitReviews).isEmpty();

        // 老师确认归档
        MvcResult confirmed = mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/confirm")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andReturn();
        String confirmedBody = confirmed.getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, String> confirmedSnapshot = JsonPath.read(confirmedBody, "$.confirmedSnapshot");
        assertThat(confirmedSnapshot).containsOnlyKeys("LESSON_PLAN", "SLIDE");

        // 三份视图：送审版、最新版、确认版
        mockMvc.perform(get("/api/v1/teaching/lesson-preps").session(teacher).param("classId", "9201"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.submittedSnapshot").isMap())
                .andExpect(jsonPath("$.confirmedSnapshot").isMap())
                .andExpect(jsonPath("$.latestSnapshot.LESSON_PLAN.versionNo").value(1))
                .andExpect(jsonPath("$.latestSnapshot.SLIDE.versionNo").value(1));
    }

    @Test
    void lateReviewAfterConfirmationKeepsConfirmedSnapshot() throws Exception {
        MockHttpSession teacher = login("teacher");
        String prepId = createPrep(teacher, "迟到建议样例");

        upload(teacher, prepId, "LESSON_PLAN", "教案-v1.md", "9001");
        upload(teacher, prepId, "SLIDE", "课件-v1.pptx", "9002");
        mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit").session(teacher).with(csrf()))
                .andExpect(status().isOk());
        MvcResult confirmed = mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/confirm")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String confirmedBody = confirmed.getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, String> confirmedSnapshot = JsonPath.read(confirmedBody, "$.confirmedSnapshot");
        String confirmedLessonPlan = confirmedSnapshot.get("LESSON_PLAN");

        // 确认后再传第二版并送审：建议迟到，确认版仍指向第一版
        upload(teacher, prepId, "LESSON_PLAN", "教案-v2.md", "9003");
        MvcResult resubmitted = mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        String resubmitBody = resubmitted.getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Boolean> lateFlags = JsonPath.read(resubmitBody, "$.reviews[*].late");
        assertThat(lateFlags).isNotEmpty();
        assertThat(lateFlags).anyMatch(flag -> Boolean.TRUE.equals(flag));

        Map<String, Object> stillConfirmed = JsonPath.read(resubmitBody, "$.confirmedSnapshot");
        assertThat(stillConfirmed.get("LESSON_PLAN")).isEqualTo(confirmedLessonPlan);
        Map<String, Object> latest = JsonPath.read(resubmitBody, "$.latestSnapshot.LESSON_PLAN");
        assertThat(latest.get("versionNo")).isEqualTo(2);
    }

    @Test
    void resubmitAfterConfirmationWithoutNewMaterialReturnsEmptyBatch() throws Exception {
        MockHttpSession teacher = login("teacher");
        String prepId = createPrep(teacher, "零建议重送样例");

        upload(teacher, prepId, "LESSON_PLAN", "教案-v1.md", "9001");
        upload(teacher, prepId, "SLIDE", "课件-v1.pptx", "9002");
        mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit").session(teacher).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/confirm").session(teacher).with(csrf()))
                .andExpect(status().isOk());

        // 确认后没有补交新材料、直接重送：本轮没有新建议，不应把上一轮旧建议当作本轮结果返回
        MvcResult resubmitted = mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        String body = resubmitted.getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Object> reviews = JsonPath.read(body, "$.reviews");
        assertThat(reviews).isEmpty();
        Map<String, Object> confirmed = JsonPath.read(body, "$.confirmedSnapshot");
        assertThat(confirmed).isNotEmpty();
    }

    @Test
    void confirmationRejectedWhenRequiredMaterialsAreMissing() throws Exception {
        MockHttpSession teacher = login("teacher");
        String prepId = createPrep(teacher, "缺件确认样例");

        // 只交教案，缺课件，直接确认归档应被拒绝
        upload(teacher, prepId, "LESSON_PLAN", "教案-v1.md", "9001");
        mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/submit").session(teacher).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/confirm").session(teacher).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PREP_MATERIALS_INCOMPLETE"));
    }

    private String createPrep(MockHttpSession teacher, String title) throws Exception {
        MvcResult created = mockMvc.perform(post("/api/v1/teaching/lesson-preps")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classId\":\"9201\",\"title\":\"" + title
                                + "\",\"requiredTypes\":[\"LESSON_PLAN\",\"SLIDE\"]}"))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(created.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.id");
    }

    private void upload(MockHttpSession session, String prepId, String type, String fileName, String fileId)
            throws Exception {
        mockMvc.perform(post("/api/v1/teaching/lesson-preps/" + prepId + "/materials")
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialType\":\"" + type + "\",\"fileName\":\"" + fileName
                                + "\",\"fileId\":\"" + fileId + "\"}"))
                .andExpect(status().isOk());
    }

    private MockHttpSession login(String username) throws Exception {
        return (MockHttpSession) mockMvc.perform(post("/api/v1/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + SAMPLE_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    private void seedAccount(long id, String username, String hash, String displayName, String roleCode) {
        jdbcTemplate.update("""
                INSERT INTO platform_account (id, username, password_hash, display_name, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'ACTIVE', NOW(3), NOW(3))
                """, id, username, hash, displayName);
        Long roleId = jdbcTemplate.queryForObject(
                "SELECT id FROM platform_role WHERE code = ?", Long.class, roleCode);
        jdbcTemplate.update("INSERT INTO platform_account_role (account_id, role_id) VALUES (?, ?)", id, roleId);
    }
}
