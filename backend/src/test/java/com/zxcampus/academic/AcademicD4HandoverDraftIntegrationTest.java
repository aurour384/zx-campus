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
import org.junit.jupiter.api.AfterEach;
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
 * 甲01/甲02/甲07（D4）：真实 MySQL + 真实登录会话下验证
 * 「教师交接只转移当前职责与待批事项、旧授课人与旧审核人保留原值、转班不改旧提交归属」
 * 以及「课程草案生成带 AI 调用追溯、未核对不入正式稿、人工核对后发布」。
 * 只在显式指定测试库时执行（ZX_TEACHING_IT=true），避免误连开发库。
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ZX_TEACHING_IT", matches = "true")
class AcademicD4HandoverDraftIntegrationTest {

    private static final String SAMPLE_PASSWORD = "Zx@12345";
    private static final long ADMIN_ID = 9911L;
    private static final long OLD_TEACHER = 9901L;
    private static final long NEW_TEACHER = 9902L;
    private static final long CLASS_ID = 9903L;
    private static final long PLAN_ID = 9904L;
    private static final long OUTLINE_ID = 9905L;
    private static final long ASSIGNMENT_ID = 9906L;
    private static final long SESSION_ID = 9907L;
    private static final long BATCH_ID = 9908L;
    private static final long SUBMISSION_ID = 9909L;
    private static final long REVIEW_ID = 9910L;
    private static final long STUDENT_ID = 9912L;
    private static final long PREP_SUBMITTED = 9913L;
    private static final long PREP_CONFIRMED = 9914L;
    private static final long DRAFT_VERSION = 9950L;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession admin;

    @BeforeEach
    void resetAndSeed() throws Exception {
        cleanup();
        jdbcTemplate.update("""
                INSERT INTO platform_account (id, username, password_hash, display_name, status)
                VALUES (?, 'handoveradmin', ?, '交接验证管理员', 'ACTIVE')
                ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash)
                """, ADMIN_ID, passwordEncoder.encode(SAMPLE_PASSWORD));
        jdbcTemplate.update("""
                INSERT IGNORE INTO platform_account_role (account_id, role_id)
                SELECT ?, id FROM platform_role WHERE code = 'ADMIN'
                """, ADMIN_ID);

        jdbcTemplate.update("""
                INSERT INTO academic_teacher (id, employee_no, name, status, created_at, updated_at)
                VALUES (?, 'T9901', '张豪', 'ACTIVE', NOW(3), NOW(3)),
                       (?, 'T9902', '接任老师', 'ACTIVE', NOW(3), NOW(3))
                """, OLD_TEACHER, NEW_TEACHER);
        jdbcTemplate.update("""
                INSERT INTO academic_class (id, class_code, name, head_teacher_id, status, created_at, updated_at)
                VALUES (?, 'D4-HO-1', '交接验证班', ?, 'ACTIVE', NOW(3), NOW(3))
                """, CLASS_ID, OLD_TEACHER);
        jdbcTemplate.update("""
                INSERT INTO academic_student (id, student_no, name, class_id, status, created_at, updated_at)
                VALUES (?, 'S9912', '转班学生', ?, 'ACTIVE', NOW(3), NOW(3))
                """, STUDENT_ID, CLASS_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_course_version (id, version_code, name, status, created_at, updated_at)
                VALUES (9950, '9950-base', '交接验证课程', 'PUBLISHED', NOW(3), NOW(3))
                """);
        jdbcTemplate.update("""
                INSERT INTO academic_course_outline_item
                    (id, course_version_id, parent_id, level, name, standard_hours, sort_order, status, ai_reviewed, created_at, updated_at)
                VALUES (?, 9950, NULL, 'STAGE', '阶段一', 2, 1, 'ACTIVE', 1, NOW(3), NOW(3))
                """, OUTLINE_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_training_plan (id, class_id, course_version_id, name, status, created_at, updated_at)
                VALUES (?, ?, 9950, '交接验证计划', 'ACTIVE', NOW(3), NOW(3))
                """, PLAN_ID, CLASS_ID);
        jdbcTemplate.update("""
                INSERT INTO academic_teaching_assignment
                    (id, training_plan_id, course_version_id, outline_item_id, teacher_id, status, created_at, updated_at)
                VALUES (?, ?, 9950, ?, ?, 'ACTIVE', NOW(3), NOW(3))
                """, ASSIGNMENT_ID, PLAN_ID, OUTLINE_ID, OLD_TEACHER);
        jdbcTemplate.update("""
                INSERT INTO academic_session
                    (id, training_plan_id, class_id, teacher_id, outline_item_id, classroom, session_date,
                     start_time, end_time, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'A101', '2026-12-26', '09:00:00', '10:00:00', 'SCHEDULED', NOW(3), NOW(3))
                """, SESSION_ID, PLAN_ID, CLASS_ID, OLD_TEACHER, OUTLINE_ID);
        jdbcTemplate.update("""
                INSERT INTO assignment_batch
                    (id, batch_no, class_id, course_version_id, teacher_id, title, task_description,
                     scope_type, receiver_count, status, published_at, due_at, version, created_by, created_at, updated_at)
                VALUES (?, 'AB-D4-HO-001', ?, 9950, ?, '交接验证批次', '任务说明',
                        'WHOLE_CLASS', 1, 'PUBLISHED', NOW(3), NOW(3), 0, ?, NOW(3), NOW(3))
                """, BATCH_ID, CLASS_ID, OLD_TEACHER, OLD_TEACHER);
        jdbcTemplate.update("""
                INSERT INTO assignment_submission
                    (id, batch_id, student_id, class_id, version_no, status, submitted_at, first_submission_flag,
                     snapshot_saved, created_at, updated_at)
                VALUES (?, ?, ?, ?, 1, 'SUBMITTED', NOW(3), 1, 0, NOW(3), NOW(3))
                """, SUBMISSION_ID, BATCH_ID, STUDENT_ID, CLASS_ID);
        jdbcTemplate.update("""
                INSERT INTO submission_review
                    (id, submission_id, batch_id, student_id, version_no, reviewer_id, decision, comment,
                     round_no, reviewed_at, created_at)
                VALUES (?, ?, ?, ?, 1, ?, 'RETURNED', '退回意见', 1, NOW(3), NOW(3))
                """, REVIEW_ID, SUBMISSION_ID, BATCH_ID, STUDENT_ID, OLD_TEACHER);
        jdbcTemplate.update("""
                INSERT INTO academic_class (id, class_code, name, status, created_at, updated_at)
                VALUES (9915, 'D4-HO-CONFIRMED', '已确认备课包验证班', 'ACTIVE', NOW(3), NOW(3))
                """);
        jdbcTemplate.update("""
                INSERT INTO academic_lesson_prep
                    (id, prep_no, class_id, teacher_id, title, required_types, status, submitted_at,
                     submitted_snapshot, version, created_by, created_at, updated_by, updated_at)
                VALUES (?, 'BP-D4-HO-1', ?, ?, '待确认备课包', 'LESSON_PLAN', 'SUBMITTED', NOW(3), '{}', 0, ?, NOW(3), ?, NOW(3)),
                       (?, 'BP-D4-HO-2', 9915, ?, '已确认备课包', 'LESSON_PLAN', 'CONFIRMED', NOW(3), '{}', 0, ?, NOW(3), ?, NOW(3))
                """, PREP_SUBMITTED, CLASS_ID, OLD_TEACHER, OLD_TEACHER, OLD_TEACHER,
                PREP_CONFIRMED, OLD_TEACHER, OLD_TEACHER, OLD_TEACHER);

        admin = login("handoveradmin");
    }

    @Test
    void handoverTransfersCurrentDutiesAndKeepsHistoryAndStudentTransferKeepsSubmissionSnapshot() throws Exception {
        mockMvc.perform(get("/api/v1/academic/teachers/" + OLD_TEACHER + "/handover-preview").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transferredClassIds[0]").value("9903"))
                .andExpect(jsonPath("$.transferredBatchIds[0]").value("9908"))
                .andExpect(jsonPath("$.transferredPrepIds[0]").value("9913"))
                .andExpect(jsonPath("$.preservedSessionCount").value(1))
                .andExpect(jsonPath("$.preservedReviewCount").value(1));

        mockMvc.perform(post("/api/v1/academic/teachers/" + OLD_TEACHER + "/handover")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"successorTeacherId\":\"9902\",\"reason\":\"岗位调整\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.successorTeacherId").value("9902"))
                .andExpect(jsonPath("$.transferredClassIds[0]").value("9903"))
                .andExpect(jsonPath("$.transferredAssignmentIds[0]").value("9906"))
                .andExpect(jsonPath("$.transferredBatchIds[0]").value("9908"))
                .andExpect(jsonPath("$.transferredPrepIds[0]").value("9913"));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT head_teacher_id FROM academic_class WHERE id = ?", Long.class, CLASS_ID)).isEqualTo(NEW_TEACHER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT teacher_id FROM academic_teaching_assignment WHERE id = ?", Long.class, ASSIGNMENT_ID))
                .isEqualTo(NEW_TEACHER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT teacher_id FROM assignment_batch WHERE id = ?", Long.class, BATCH_ID)).isEqualTo(NEW_TEACHER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT teacher_id FROM academic_lesson_prep WHERE id = ?", Long.class, PREP_SUBMITTED))
                .isEqualTo(NEW_TEACHER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT teacher_id FROM academic_lesson_prep WHERE id = ?", Long.class, PREP_CONFIRMED))
                .isEqualTo(OLD_TEACHER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT teacher_id FROM academic_session WHERE id = ?", Long.class, SESSION_ID)).isEqualTo(OLD_TEACHER);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT reviewer_id FROM submission_review WHERE id = ?", Long.class, REVIEW_ID)).isEqualTo(OLD_TEACHER);

        // 甲02 转班只改当前 class_id，旧提交班级快照保留
        jdbcTemplate.update("""
                INSERT INTO academic_class (id, class_code, name, status, created_at, updated_at)
                VALUES (9909, 'D4-HO-2', '转入班', 'ACTIVE', NOW(3), NOW(3))
                """);
        mockMvc.perform(post("/api/v1/academic/students/" + STUDENT_ID + "/class")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"classId\":\"9909\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.classId").value("9909"));
        assertThat(jdbcTemplate.queryForObject(
                "SELECT class_id FROM assignment_submission WHERE id = ?", Long.class, SUBMISSION_ID))
                .isEqualTo(CLASS_ID);
    }

    @Test
    void courseDraftRequiresManualReviewBeforeEnteringOfficialOutline() throws Exception {
        MvcResult generated = mockMvc.perform(post("/api/v1/academic/course-versions/drafts")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"versionCode":"9950-v1","name":"AI 课程草案","initiatorId":"9911",
                                 "topicHints":["需求分析","项目联调"]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionCode").value("9950-v1"))
                .andExpect(jsonPath("$.invocationId").isNotEmpty())
                .andExpect(jsonPath("$.simulated").isBoolean())
                .andExpect(jsonPath("$.unreviewedCount").value(7))
                .andReturn();
        String draftJson = generated.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String draftVersionId = JsonPath.read(draftJson, "$.courseVersionId");
        Boolean simulated = JsonPath.read(draftJson, "$.simulated");
        assertThat(simulated).isNotNull();

        mockMvc.perform(post("/api/v1/academic/course-versions/" + draftVersionId + "/publish")
                        .session(admin).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String outlineJson = mockMvc.perform(get("/api/v1/academic/course-versions/" + draftVersionId + "/outline-items")
                        .session(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> allIds = JsonPath.read(outlineJson, "$[*].itemId");
        assertThat(allIds).hasSize(7);

        mockMvc.perform(post("/api/v1/academic/course-versions/" + draftVersionId + "/draft-review")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"itemIds\":" + toJsonArray(allIds) + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reviewedCount").value(7))
                .andExpect(jsonPath("$.unreviewedCount").value(0))
                .andExpect(jsonPath("$.canPublish").value(true));

        mockMvc.perform(post("/api/v1/academic/course-versions/" + draftVersionId + "/publish")
                        .session(admin).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonCount").value(2))
                .andExpect(jsonPath("$.totalHours").value(4));
    }

    @AfterEach
    void cleanup() {
        jdbcTemplate.update("DELETE FROM insight_ai_task WHERE biz_ref IN "
                + "(SELECT id FROM insight_ai_invocation WHERE biz_type='COURSE_DRAFT' AND biz_id='9950-v1')");
        jdbcTemplate.update("DELETE FROM insight_ai_invocation_attempt WHERE invocation_id IN "
                + "(SELECT id FROM insight_ai_invocation WHERE biz_type='COURSE_DRAFT' AND biz_id='9950-v1')");
        jdbcTemplate.update("DELETE FROM insight_ai_invocation WHERE biz_type='COURSE_DRAFT' AND biz_id='9950-v1'");
        jdbcTemplate.update("DELETE FROM academic_lesson_review WHERE prep_id IN (?, ?)", PREP_SUBMITTED, PREP_CONFIRMED);
        jdbcTemplate.update("DELETE FROM academic_lesson_material WHERE prep_id IN (?, ?)", PREP_SUBMITTED, PREP_CONFIRMED);
        jdbcTemplate.update("DELETE FROM academic_lesson_prep WHERE id IN (?, ?)", PREP_SUBMITTED, PREP_CONFIRMED);
        jdbcTemplate.update("DELETE FROM submission_review WHERE id = ?", REVIEW_ID);
        jdbcTemplate.update("DELETE FROM assignment_submission_item WHERE submission_id = ?", SUBMISSION_ID);
        jdbcTemplate.update("DELETE FROM assignment_submission WHERE id = ?", SUBMISSION_ID);
        jdbcTemplate.update("DELETE FROM assignment_batch_item WHERE batch_id = ?", BATCH_ID);
        jdbcTemplate.update("DELETE FROM assignment_batch_receiver WHERE batch_id = ?", BATCH_ID);
        jdbcTemplate.update("DELETE FROM assignment_batch WHERE id = ?", BATCH_ID);
        jdbcTemplate.update("DELETE FROM academic_session WHERE id = ?", SESSION_ID);
        jdbcTemplate.update("DELETE FROM academic_teaching_assignment WHERE id = ?", ASSIGNMENT_ID);
        jdbcTemplate.update("DELETE FROM academic_training_plan WHERE id = ?", PLAN_ID);
        jdbcTemplate.update("""
                UPDATE academic_course_outline_item SET parent_id = NULL
                WHERE course_version_id = ? OR course_version_id IN
                    (SELECT id FROM academic_course_version WHERE version_code = '9950-v1')
                """, DRAFT_VERSION);
        jdbcTemplate.update("""
                DELETE FROM academic_course_outline_item
                WHERE course_version_id = ? OR course_version_id IN
                    (SELECT id FROM academic_course_version WHERE version_code = '9950-v1')
                """, DRAFT_VERSION);
        jdbcTemplate.update("DELETE FROM academic_course_version WHERE id = ? OR version_code = '9950-v1'", DRAFT_VERSION);
        jdbcTemplate.update("UPDATE academic_student SET class_id = NULL WHERE id = ?", STUDENT_ID);
        jdbcTemplate.update("DELETE FROM academic_student WHERE id = ?", STUDENT_ID);
        jdbcTemplate.update("UPDATE academic_class SET head_teacher_id = NULL WHERE id IN (?, ?, ?)", CLASS_ID, 9915L, 9909L);
        jdbcTemplate.update("DELETE FROM academic_class WHERE id IN (?, ?, ?)", CLASS_ID, 9915L, 9909L);
        jdbcTemplate.update("DELETE FROM academic_teacher WHERE id IN (?, ?)", OLD_TEACHER, NEW_TEACHER);
    }

    private static String toJsonArray(List<String> values) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append('"').append(values.get(i)).append('"');
        }
        return sb.append(']').toString();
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
