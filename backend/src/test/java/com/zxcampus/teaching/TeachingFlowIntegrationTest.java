package com.zxcampus.teaching;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
 * D2 联合检查：真实 MySQL + 真实登录会话下，老师选班发布 → 学生提交 → 教师看到待审项。
 * 只在显式指定测试库时执行（ZX_TEACHING_IT=true），避免误连开发库；CI 的 MySQL 服务满足该条件。
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ZX_TEACHING_IT", matches = "true")
class TeachingFlowIntegrationTest {

    private static final String SAMPLE_PASSWORD = "Zx@12345";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetAndSeed() {
        jdbcTemplate.update("DELETE FROM teaching_question_followup");
        jdbcTemplate.update("DELETE FROM teaching_class_question");
        jdbcTemplate.update("DELETE FROM teaching_job_material");
        jdbcTemplate.update("DELETE FROM teaching_job_position");
        jdbcTemplate.update("DELETE FROM insight_learning_assist_record");
        jdbcTemplate.update("DELETE FROM assignment_submission_item");
        jdbcTemplate.update("DELETE FROM submission_review");
        // previous_submission_id 自引用外键，补交链必须先删新版本再删旧版本。
        jdbcTemplate.update("DELETE FROM assignment_submission ORDER BY version_no DESC");
        jdbcTemplate.update("DELETE FROM assignment_batch_item");
        jdbcTemplate.update("DELETE FROM assignment_batch_receiver");
        jdbcTemplate.update("DELETE FROM assignment_batch");
        jdbcTemplate.update("DELETE FROM teaching_session_student_status");
        jdbcTemplate.update("DELETE FROM teaching_course_student_progress");
        jdbcTemplate.update("DELETE FROM teaching_session_record");
        jdbcTemplate.update("DELETE FROM teaching_change_log");
        jdbcTemplate.update("DELETE FROM platform_file_object WHERE id IN (8101, 8102, 8103)");
        jdbcTemplate.update("DELETE FROM academic_training_plan WHERE class_id IN (1001, 1002)");
        jdbcTemplate.update("DELETE FROM academic_course_version WHERE id IN (4101, 4102)");
        jdbcTemplate.update("DELETE FROM academic_student WHERE id IN (3001, 3002, 3003)");
        jdbcTemplate.update("DELETE FROM academic_class WHERE id IN (1001, 1002)");
        jdbcTemplate.update("DELETE FROM academic_teacher WHERE id IN (2001, 2002)");
        jdbcTemplate.update("DELETE FROM platform_account_role WHERE account_id IN (1, 2001, 2002, 3001, 3002, 3003)");
        jdbcTemplate.update("DELETE FROM platform_account WHERE id IN (1, 2001, 2002, 3001, 3002, 3003)");

        String hash = passwordEncoder.encode(SAMPLE_PASSWORD);
        seedAccount(1L, "admin", hash, "平台管理员", "ADMIN");
        seedAccount(2001L, "teacher", hash, "张豪", "TEACHER");
        seedAccount(2002L, "teacher2", hash, "李文博", "TEACHER");
        seedAccount(3001L, "student", hash, "陈思宁", "STUDENT");
        seedAccount(3002L, "student2", hash, "周子墨", "STUDENT");
        seedAccount(3003L, "student3", hash, "外班学生", "STUDENT");

        jdbcTemplate.update("""
                INSERT INTO academic_teacher (id, employee_no, name, account_id, status, created_at, updated_at)
                VALUES (2001, 'T2001', '张豪', '2001', 'ACTIVE', NOW(3), NOW(3)),
                       (2002, 'T2002', '李文博', '2002', 'ACTIVE', NOW(3), NOW(3))
                """);
        jdbcTemplate.update("""
                INSERT INTO academic_class
                    (id, class_code, name, head_teacher_id, course_version_id, status, created_at, updated_at)
                VALUES (1001, 'ZX-2026-A', '软件1班', 2001, 4001, 'ACTIVE', NOW(3), NOW(3)),
                       (1002, 'ZX-2026-B', '软件2班', 2002, 4002, 'ACTIVE', NOW(3), NOW(3))
                """);
        jdbcTemplate.update("""
                INSERT INTO academic_student
                    (id, student_no, name, account_id, class_id, status, created_at, updated_at)
                VALUES (3001, 'S3001', '陈思宁', '3001', 1001, 'ACTIVE', NOW(3), NOW(3)),
                       (3002, 'S3002', '周子墨', '3002', 1001, 'ACTIVE', NOW(3), NOW(3)),
                       (3003, 'S3003', '外班学生', '3003', 1002, 'ACTIVE', NOW(3), NOW(3))
                """);
    }

    @Test
    void jointCheckTeacherPublishesStudentSubmitsTeacherSeesPending() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001", "3002"), "WHOLE_CLASS", "2026-12-28T23:59:00+08:00");
        publish(teacher, batchId);

        MockHttpSession student = login("student");
        MvcResult mine = mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].batchId").value(batchId))
                .andExpect(jsonPath("$[0].mySubmissionStatus").value(nullValue()))
                .andReturn();
        String mineJson = mine.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String textItemId = JsonPath.read(mineJson, "$[0].items[0].batchItemId");
        String branchItemId = JsonPath.read(mineJson, "$[0].items[1].batchItemId");

        String submitBody = """
                {"summary":"首次提交","repoUrl":"https://github.com/aurour384/zx-campus",
                 "branchUrl":"https://github.com/aurour384/zx-campus/tree/feat/student-3001",
                 "items":[{"batchItemId":"%s","textContent":"需求文档正文"},
                          {"batchItemId":"%s","externalUrl":"https://github.com/aurour384/zx-campus/tree/feat/student-3001"}]}
                """.formatted(textItemId, branchItemId);
        MvcResult submitted = mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(submitBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(1))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.snapshotSaved").value(false))
                .andExpect(jsonPath("$.snapshotNote").value("仅记录分支地址，未留存当时的代码快照"))
                .andReturn();
        String submissionId = JsonPath.read(
                submitted.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.submissionId");

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .param("status", "SUBMITTED").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].studentId").value("3001"))
                .andExpect(jsonPath("$[0].studentName").value("陈思宁"))
                .andExpect(jsonPath("$[0].status").value("SUBMITTED"));

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId)
                        .session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshotSaved").value(false))
                .andExpect(jsonPath("$.items.length()").value(2));

        Integer submissions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM assignment_submission WHERE batch_id = ?", Integer.class, Long.parseLong(batchId));
        assertThat(submissions).isEqualTo(1);
        String note = jdbcTemplate.queryForObject(
                "SELECT snapshot_note FROM assignment_submission WHERE batch_id = ?", String.class, Long.parseLong(batchId));
        assertThat(note).contains("未留存");
    }

    @Test
    void emptyReceiverListCannotPublish() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of(), "WHOLE_CLASS", "2026-12-28T23:59:00+08:00");

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/publish")
                        .session(teacher).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMPTY_RECEIVER_LIST"));
    }

    @Test
    void crossClassReceiverIsRejectedWith403() throws Exception {
        MockHttpSession teacher = login("teacher");

        mockMvc.perform(post("/api/v1/teaching/assignment-batches")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody(List.of("3003"), "SINGLE_STUDENT", "2026-12-28T23:59:00+08:00")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CROSS_CLASS_RECEIVER"));
    }

    @Test
    void changingSecondBatchDueDateDoesNotAffectFirstBatch() throws Exception {
        MockHttpSession teacher = login("teacher");
        String first = createBatch(teacher, List.of("3001", "3002"), "WHOLE_CLASS", "2026-12-26T23:59:00+08:00");
        publish(teacher, first);
        String second = createBatch(teacher, List.of("3001"), "SINGLE_STUDENT", "2026-12-28T23:59:00+08:00");
        publish(teacher, second);

        mockMvc.perform(patch("/api/v1/teaching/assignment-batches/" + second)
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dueAt":"2026-12-29T23:59:00+08:00","reason":"学生申请延后"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueAt").value("2026-12-29T23:59:00+08:00"));

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + first).session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueAt").value("2026-12-26T23:59:00+08:00"));
        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + second).session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dueAt").value("2026-12-29T23:59:00+08:00"));

        Integer logs = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM teaching_change_log
                WHERE object_type = 'ASSIGNMENT_BATCH' AND object_id = ? AND field_code = 'due_at'
                """, Integer.class, Long.parseLong(second));
        assertThat(logs).isEqualTo(1);
    }

    @Test
    void missingRequiredItemsReturnCodesAndContentCanBeResubmitted() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001", "3002"), "WHOLE_CLASS", "2026-12-28T23:59:00+08:00");
        publish(teacher, batchId);

        MockHttpSession student = login("student");
        MvcResult mine = mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andReturn();
        String mineJson = mine.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String textItemId = JsonPath.read(mineJson, "$[0].items[0].batchItemId");
        String branchItemId = JsonPath.read(mineJson, "$[0].items[1].batchItemId");

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"batchItemId":"%s","textContent":"已填写的正文"}]}
                                """.formatted(textItemId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MISSING_REQUIRED_ITEMS"))
                .andExpect(jsonPath("$.missingItemCodes[0]").value("BRANCH"));

        mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andExpect(jsonPath("$[0].mySubmissionStatus").value(nullValue()));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"batchItemId":"%s","textContent":"已填写的正文"},
                                          {"batchItemId":"%s","externalUrl":"https://github.com/aurour384/zx-campus/tree/feat/student-3001"}]}
                                """.formatted(textItemId, branchItemId)))
                .andExpect(status().isCreated());
    }

    @Test
    void otherClassTeacherCannotPublishOrReview() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001", "3002"), "WHOLE_CLASS", "2026-12-28T23:59:00+08:00");

        MockHttpSession otherTeacher = login("teacher2");
        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/publish")
                        .session(otherTeacher).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_CLASS_TEACHER"));
    }

    /** D3 联合检查①：V1 退回 → V2 补交 → 通过后，V1 原件与退回意见仍可回看。 */
    @Test
    void returnResubmitAndPassKeepVersionOneOriginalAndReviewComment() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001"), "SINGLE_STUDENT", futureDueAt());
        publish(teacher, batchId);

        MockHttpSession student = login("student");
        String[] itemIds = mineItemIds(student);
        String v1Id = submitAssignment(student, batchId, itemIds, "第一版的需求文档");

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + v1Id + "/reviews")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"RETURNED","comment":"分支里没有需求文档","requiredFix":"补需求文档到 feat/student-3001 后补交"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.decision").value("RETURNED"))
                .andExpect(jsonPath("$.roundNo").value(1))
                .andExpect(jsonPath("$.reviewerId").value("2001"))
                .andExpect(jsonPath("$.submissionStatus").value("RETURNED"));

        mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andExpect(jsonPath("$[0].mySubmissionStatus").value("RETURNED"))
                .andExpect(jsonPath("$[0].reviewComment").value("分支里没有需求文档"))
                .andExpect(jsonPath("$[0].reviewRequiredFix").value("补需求文档到 feat/student-3001 后补交"))
                .andExpect(jsonPath("$[0].canResubmit").value(true));

        MvcResult resubmitted = mockMvc.perform(
                        post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                                .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                                .content(submissionBody(itemIds[0], itemIds[1], "第二版补齐的需求文档")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(2))
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn();
        String v2Id = JsonPath.read(
                resubmitted.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.submissionId");

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .param("status", "SUBMITTED").session(teacher))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].versionNo").value(2));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + v2Id + "/reviews")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"PASSED","comment":"补齐后通过"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.decision").value("PASSED"));

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + v1Id)
                        .session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.versionNo").value(1))
                .andExpect(jsonPath("$.status").value("RETURNED"))
                .andExpect(jsonPath("$.latestVersion").value(false))
                .andExpect(jsonPath("$.latestReview.decision").value("RETURNED"))
                .andExpect(jsonPath("$.latestReview.comment").value("分支里没有需求文档"))
                .andExpect(jsonPath("$.items[0].textContent").value("第一版的需求文档"))
                .andExpect(jsonPath("$.versions.length()").value(2))
                .andExpect(jsonPath("$.versions[0].reviews[0].decision").value("RETURNED"))
                .andExpect(jsonPath("$.versions[1].previousSubmissionId").value(v1Id))
                .andExpect(jsonPath("$.versions[1].status").value("PASSED"));

        mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andExpect(jsonPath("$[0].myVersionNo").value(2))
                .andExpect(jsonPath("$[0].reviewDecision").value("PASSED"))
                .andExpect(jsonPath("$[0].canResubmit").value(false));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + v1Id + "/reviews")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"PASSED","comment":"误操作"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBMISSION_SUPERSEDED"));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(submissionBody(itemIds[0], itemIds[1], "通过后再交一版")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SUBMISSION_ALREADY_PASSED"));
    }

    /** D3 联合检查②：另一班老师打不开提交记录，也不能下结论。 */
    @Test
    void otherClassTeacherCannotOpenSubmissionRecordOrReview() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001"), "SINGLE_STUDENT", futureDueAt());
        publish(teacher, batchId);
        MockHttpSession student = login("student");
        String submissionId = submitAssignment(student, batchId, mineItemIds(student), "需求文档");

        MockHttpSession otherTeacher = login("teacher2");
        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId)
                        .session(otherTeacher))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_CLASS_TEACHER"));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId + "/reviews")
                        .session(otherTeacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"PASSED","comment":"越权通过"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_CLASS_TEACHER"));

        Integer reviews = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM submission_review WHERE submission_id = ?", Integer.class, Long.parseLong(submissionId));
        assertThat(reviews).isZero();
    }

    /** D4 乙06 联合检查：疑问只供本人、负责老师、授权管理者查看；跟进追加记录且评教关闭仍可记录。 */
    @Test
    void classQuestionVisibleOnlyToOwnerTeacherAndAdminAndFollowUpAppends() throws Exception {
        MockHttpSession student = login("student");
        MvcResult asked = mockMvc.perform(post("/api/v1/teaching/class-questions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"knowledgePoint":"事务隔离","content":"可重复读为什么仍会幻读"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.studentId").value("3001"))
                .andExpect(jsonPath("$.classId").value("1001"))
                .andExpect(jsonPath("$.courseVersionId").value("4001"))
                .andExpect(jsonPath("$.followups.length()").value(0))
                .andReturn();
        String questionId = JsonPath.read(
                asked.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.questionId");

        mockMvc.perform(get("/api/v1/teaching/class-questions/mine").session(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        MockHttpSession teacher = login("teacher");
        mockMvc.perform(get("/api/v1/teaching/class-questions").param("classId", "1001").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("可重复读为什么仍会幻读"));

        MockHttpSession otherTeacher = login("teacher2");
        mockMvc.perform(get("/api/v1/teaching/class-questions").param("classId", "1001").session(otherTeacher))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_CLASS_TEACHER"));

        MockHttpSession student2 = login("student2");
        mockMvc.perform(get("/api/v1/teaching/class-questions/" + questionId).session(student2))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_QUESTION_OWNER"));

        mockMvc.perform(post("/api/v1/teaching/class-questions/" + questionId + "/followups")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"下次课用 MVCC 版本链讲幻读"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("FOLLOWED"))
                .andExpect(jsonPath("$.followups.length()").value(1))
                .andExpect(jsonPath("$.followups[0].teacherId").value("2001"));

        mockMvc.perform(get("/api/v1/teaching/class-questions/mine").session(student))
                .andExpect(jsonPath("$[0].status").value("FOLLOWED"))
                .andExpect(jsonPath("$[0].followups[0].content").value("下次课用 MVCC 版本链讲幻读"));

        MockHttpSession admin = login("admin");
        mockMvc.perform(get("/api/v1/teaching/class-questions").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(post("/api/v1/teaching/class-questions/" + questionId + "/followups")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"content":"管理员不代老师跟进"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
    }

    /** D4 乙07 联合检查：岗位维护、本人材料选择与移除、自填要求、岗位撤下后仍可匹配。 */
    @Test
    void jobPositionAndMaterialSelectionSupportSelfRequirementAndDisable() throws Exception {
        MockHttpSession admin = login("admin");
        MvcResult created = mockMvc.perform(post("/api/v1/teaching/job-positions")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Java 后端开发实习生","source":"校园招聘平台",
                                 "duties":"参与教学平台后端接口开发与测试","skillRequirements":"Java、Spring Boot、MySQL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ENABLED"))
                .andReturn();
        String positionId = JsonPath.read(
                created.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.positionId");

        MockHttpSession teacher = login("teacher");
        mockMvc.perform(post("/api/v1/teaching/job-positions")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"越权岗位","source":"校园招聘平台","duties":"职责","skillRequirements":"要求"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));

        mockMvc.perform(post("/api/v1/teaching/progress/students/3001/learned")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","learned":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learned").value(true));

        MockHttpSession student = login("student");
        mockMvc.perform(get("/api/v1/teaching/job-materials/catalog").session(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].materialType").value("COURSE_PROGRESS"))
                .andExpect(jsonPath("$[0].refId").value("4001"))
                .andExpect(jsonPath("$[0].label").value("课程已学：4001"));

        MvcResult selected = mockMvc.perform(post("/api/v1/teaching/job-materials")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"materialType":"COURSE_PROGRESS","refId":"4001"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.label").value("课程已学：4001"))
                .andReturn();
        String materialId = JsonPath.read(
                selected.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.materialId");

        mockMvc.perform(delete("/api/v1/teaching/job-materials/" + materialId).session(student).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/teaching/job-materials/mine").session(student))
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(post("/api/v1/teaching/job-materials")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"materialType":"COURSE_PROGRESS","refId":"4001"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.materialId").value(materialId));

        mockMvc.perform(post("/api/v1/teaching/job-materials/match")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialIds\":[\"" + materialId + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("JOB_REQUIREMENT_MISSING"));

        mockMvc.perform(post("/api/v1/teaching/job-materials/match")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"positionId\":\"" + positionId + "\",\"materialIds\":[\"" + materialId + "\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.positionTitle").value("Java 后端开发实习生"))
                .andExpect(jsonPath("$.positionSource").value("校园招聘平台"))
                .andExpect(jsonPath("$.materials[0]").value("课程已学：4001"))
                .andExpect(jsonPath("$.evidenceBasis").exists())
                .andExpect(jsonPath("$.simulated").value(true));

        mockMvc.perform(get("/api/v1/teaching/job-materials/matches").session(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        mockMvc.perform(patch("/api/v1/teaching/job-positions/" + positionId)
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Java 后端开发实习生","source":"校园招聘平台",
                                 "duties":"参与教学平台后端接口开发与测试","skillRequirements":"Java、Spring Boot、MySQL",
                                 "status":"DISABLED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        mockMvc.perform(post("/api/v1/teaching/job-materials/match")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"positionId\":\"" + positionId + "\",\"materialIds\":[\"" + materialId + "\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("JOB_POSITION_UNAVAILABLE"));

        mockMvc.perform(post("/api/v1/teaching/job-materials/match")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jobRequirement\":\"Java 基础与 SQL\",\"materialIds\":[\"" + materialId + "\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.jobRequirement").value("Java 基础与 SQL"));

        MockHttpSession student2 = login("student2");
        mockMvc.perform(delete("/api/v1/teaching/job-materials/" + materialId).session(student2).with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_MATERIAL_OWNER"));
    }

    /** D4 乙01/乙05 联合检查：作业通过和回看历史都不改变课程已学，已学只由负责老师确认。 */
    @Test
    void assignmentPassedDoesNotChangeCourseLearnedState() throws Exception {
        MockHttpSession teacher = login("teacher");
        MvcResult recorded = mockMvc.perform(post("/api/v1/teaching/sessions/5001/records")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","actualStartAt":"2026-12-26T09:00:00+08:00",
                                 "actualEndAt":"2026-12-26T11:00:00+08:00","actualContent":"事务与索引"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String recordId = JsonPath.read(
                recorded.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.recordId");

        mockMvc.perform(post("/api/v1/teaching/session-records/" + recordId + "/students/3002/completion")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        String batchId = createBatch(teacher, List.of("3002"), "SINGLE_STUDENT", futureDueAt());
        publish(teacher, batchId);
        MockHttpSession student2 = login("student2");
        String submissionId = submitAssignment(student2, batchId, mineItemIds(student2), "作业正文");

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId + "/reviews")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"PASSED","comment":"作业完成度好"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.decision").value("PASSED"));

        mockMvc.perform(get("/api/v1/teaching/progress/students/3002").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learned").value(false));
        mockMvc.perform(get("/api/v1/teaching/progress/me").session(student2))
                .andExpect(jsonPath("$.learned").value(false));

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId)
                        .session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PASSED"))
                .andExpect(jsonPath("$.versions.length()").value(1));
        mockMvc.perform(get("/api/v1/teaching/progress/students/3002").session(teacher))
                .andExpect(jsonPath("$.learned").value(false));

        mockMvc.perform(post("/api/v1/teaching/progress/students/3001/learned")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","learned":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learned").value(true));
        mockMvc.perform(get("/api/v1/teaching/progress/students/3002").session(teacher))
                .andExpect(jsonPath("$.learned").value(false));

        Integer learnedRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM teaching_course_student_progress WHERE learned_flag = 1", Integer.class);
        assertThat(learnedRows).isEqualTo(1);
    }

    /** 丙01 补充：管理员可读全量批次与提交，教师仍只看到本人班级范围，学生不可读。 */
    @Test
    void adminReadsAllBatchesAndSubmissionsWhileTeacherStaysInScope() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batch1001 = createBatch(teacher, List.of("3001", "3002"), "WHOLE_CLASS", futureDueAt());
        publish(teacher, batch1001);

        MockHttpSession admin = login("admin");
        mockMvc.perform(get("/api/v1/teaching/assignment-batches").session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].batchId").value(batch1001));
        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batch1001).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.batchId").value(batch1001));
        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batch1001 + "/submissions").session(admin))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/teaching/assignment-batches").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].batchId").value(batch1001));

        // 另一班教师看不到 1001 的批次，管理员则不受班级范围限制。
        MockHttpSession teacher2 = login("teacher2");
        mockMvc.perform(get("/api/v1/teaching/assignment-batches").session(teacher2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        MockHttpSession student = login("student");
        mockMvc.perform(get("/api/v1/teaching/assignment-batches").session(student))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
    }

    /** 丙02 补充：授课记录、提交版本与审核结论可按统一引用编号取数，供监督问题与改进证据引用。 */
    @Test
    void evidenceReferencesCoverRecordSubmissionAndReviewForSupervision() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001"), "SINGLE_STUDENT", futureDueAt());
        publish(teacher, batchId);

        MockHttpSession student = login("student");
        String submissionId = submitAssignment(student, batchId, mineItemIds(student), "需求文档正文");
        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId + "/reviews")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"RETURNED","comment":"分支里没有需求文档","requiredFix":"补齐后补交"}
                                """))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/teaching/sessions/5001/records")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","actualStartAt":"2026-12-26T09:00:00+08:00",
                                 "actualEndAt":"2026-12-26T11:00:00+08:00","actualContent":"事务与索引"}
                                """))
                .andExpect(status().isCreated());

        MockHttpSession admin = login("admin");
        mockMvc.perform(get("/api/v1/teaching/evidence-references")
                        .session(admin).param("classId", "1001").param("batchId", batchId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.recordType=='TEACHING_RECORD')].referenceNo").isNotEmpty())
                .andExpect(jsonPath("$[?(@.referenceNo=='TR-SUBMISSION-" + submissionId + "')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.recordType=='FEEDBACK')].summary").isNotEmpty())
                .andExpect(jsonPath("$[?(@.recordType=='SUBMISSION_VERSION')].detailPath")
                        .value("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId));

        mockMvc.perform(get("/api/v1/teaching/evidence-references")
                        .session(teacher).param("classId", "1001"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/teaching/evidence-references")
                        .session(teacher).param("classId", "1002"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_CLASS_TEACHER"));

        mockMvc.perform(get("/api/v1/teaching/evidence-references").session(student))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
    }

    /** 3.16 补充：答疑/模拟面试/简历辅助业务入口只用本人已选材料，结果如实标注模拟。 */
    @Test
    void learningAssistanceEntriesUseSelectedMaterialsAndMarkSimulated() throws Exception {
        MockHttpSession teacher = login("teacher");
        mockMvc.perform(post("/api/v1/teaching/progress/students/3001/learned")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","learned":true}
                                """))
                .andExpect(status().isOk());

        MockHttpSession student = login("student");
        MvcResult selected = mockMvc.perform(post("/api/v1/teaching/job-materials")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"materialType":"COURSE_PROGRESS","refId":"4001"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String materialId = JsonPath.read(
                selected.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.materialId");

        mockMvc.perform(post("/api/v1/teaching/learning-assistance/qa")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"materialIds":["%s"],"inputText":"组件之间如何传递状态？"}
                                """.formatted(materialId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.serviceType").value("QA"))
                .andExpect(jsonPath("$.simulated").value(true))
                .andExpect(jsonPath("$.selectedMaterials[0]").value("课程已学：4001"))
                .andExpect(jsonPath("$.evidenceBasis").exists());

        mockMvc.perform(post("/api/v1/teaching/learning-assistance/qa")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialIds\":[\"" + materialId + "\"],\"inputText\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/teaching/learning-assistance/interview")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialIds\":[\"" + materialId + "\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("JOB_REQUIREMENT_MISSING"));

        mockMvc.perform(post("/api/v1/teaching/learning-assistance/interview")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialIds\":[\"" + materialId + "\"],\"jobRequirement\":\"Java 基础与 SQL\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.serviceType").value("INTERVIEW"))
                .andExpect(jsonPath("$.jobRequirement").value("Java 基础与 SQL"));

        mockMvc.perform(post("/api/v1/teaching/learning-assistance/resume")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialIds\":[\"" + materialId + "\"]}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.serviceType").value("RESUME"));

        mockMvc.perform(get("/api/v1/teaching/learning-assistance/records")
                        .session(student).param("serviceType", "QA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].serviceType").value("QA"));

        mockMvc.perform(post("/api/v1/teaching/learning-assistance/qa")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"materialIds\":[\"" + materialId + "\"],\"inputText\":\"老师越权调用\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ROLE_NOT_ALLOWED"));
    }

    /** D5：作业 FILE 交付项只接受本人上传、用途 SUBMISSION 且绑定本批班级的文件。 */
    @Test
    void submissionFileMustBelongToStudentAndBatchClass() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createFileBatch(teacher);
        publish(teacher, batchId);
        jdbcTemplate.update("""
                INSERT INTO platform_file_object
                    (id, file_name, content_type, size_bytes, purpose, version_no, storage_key,
                     class_id, uploaded_by, uploaded_at, status)
                VALUES (8101, 'other.pdf', 'application/pdf', 10, 'SUBMISSION', 1, 'd5-other',
                        1001, 3002, NOW(3), 'AVAILABLE'),
                       (8102, 'cross.pdf', 'application/pdf', 10, 'SUBMISSION', 1, 'd5-cross',
                        1002, 3001, NOW(3), 'AVAILABLE'),
                       (8103, 'own.pdf', 'application/pdf', 10, 'SUBMISSION', 1, 'd5-own',
                        1001, 3001, NOW(3), 'AVAILABLE')
                """);

        MockHttpSession student = login("student");
        MvcResult mine = mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andExpect(status().isOk())
                .andReturn();
        String fileItemId = JsonPath.read(
                mine.getResponse().getContentAsString(StandardCharsets.UTF_8), "$[0].items[0].batchItemId");

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(fileSubmissionBody(fileItemId, "8101")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FILE_NOT_OWNED"));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(fileSubmissionBody(fileItemId, "8102")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FILE_CLASS_MISMATCH"));

        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(fileSubmissionBody(fileItemId, "8103")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionNo").value(1));

        // 下载授权：本班教师可读元信息，同班其他学生不能读他人的 SUBMISSION 文件。
        mockMvc.perform(get("/api/v1/platform/files/8103").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileId").value("8103"));
        mockMvc.perform(get("/api/v1/platform/files/8103").session(login("student2")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FILE_ACCESS_DENIED"));
    }

    /** D5：排课/培养计划版本优先，作业、课堂记录与进度确认在缺省时读到同一版本。 */
    @Test
    void defaultCourseVersionPrefersActiveTrainingPlanOverClassBinding() throws Exception {
        jdbcTemplate.update("""
                INSERT INTO academic_course_version
                    (id, version_code, name, status, published_at, created_at, updated_at)
                VALUES (4101, 'D5-V4101', '班级绑定版本', 'PUBLISHED', NOW(3), NOW(3), NOW(3)),
                       (4102, 'D5-V4102', '培养计划版本', 'PUBLISHED', NOW(3), NOW(3), NOW(3))
                """);
        jdbcTemplate.update("""
                INSERT INTO academic_training_plan
                    (id, class_id, course_version_id, name, status, created_at, updated_at)
                VALUES (7101, 1001, 4102, '软件1班培养计划', 'ACTIVE', NOW(3), NOW(3))
                """);
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001", "3002"), "WHOLE_CLASS", futureDueAt());

        mockMvc.perform(get("/api/v1/teaching/assignment-batches/" + batchId).session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseVersionId").value("4102"));

        mockMvc.perform(post("/api/v1/teaching/sessions/5002/records")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","actualStartAt":"2026-12-27T09:00:00+08:00",
                                 "actualEndAt":"2026-12-27T11:00:00+08:00","actualContent":"培养计划版本口径"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.courseVersionId").value("4102"));

        mockMvc.perform(post("/api/v1/teaching/progress/students/3001/learned")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","learned":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.courseVersionId").value("4102"));

        Integer batchVersion = jdbcTemplate.queryForObject(
                "SELECT course_version_id FROM assignment_batch WHERE id = ?", Integer.class, Long.parseLong(batchId));
        assertThat(batchVersion).isEqualTo(4102);
    }

    /** 乙05：成长履历并列展示已提交作品与老师确认的进度，草稿不入履历，越权查看被拒。 */
    @Test
    void growthResumeListsSubmittedWorksAndConfirmedProgress() throws Exception {
        MockHttpSession teacher = login("teacher");
        String batchId = createBatch(teacher, List.of("3001"), "SINGLE_STUDENT", futureDueAt());
        publish(teacher, batchId);
        MockHttpSession student = login("student");
        String submissionId = submitAssignment(student, batchId, mineItemIds(student), "需求文档正文");
        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions/" + submissionId + "/reviews")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"PASSED","comment":"作品完整"}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/teaching/progress/students/3001/learned")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","learned":true}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/teaching/growth-records/me").session(student))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentId").value("3001"))
                .andExpect(jsonPath("$.studentName").value("陈思宁"))
                .andExpect(jsonPath("$.progress[0].learned").value(true))
                .andExpect(jsonPath("$.works.length()").value(1))
                .andExpect(jsonPath("$.works[0].batchId").value(batchId))
                .andExpect(jsonPath("$.works[0].batchNo").isNotEmpty())
                .andExpect(jsonPath("$.works[0].teacherName").value("张豪"))
                .andExpect(jsonPath("$.works[0].versionNo").value(1))
                .andExpect(jsonPath("$.works[0].status").value("PASSED"))
                .andExpect(jsonPath("$.works[0].items.length()").value(2))
                .andExpect(jsonPath("$.works[0].reviews[0].decision").value("PASSED"))
                .andExpect(jsonPath("$.works[0].reviews[0].reviewerName").value("张豪"));

        mockMvc.perform(get("/api/v1/teaching/growth-records").session(login("admin")).param("studentId", "3001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.works.length()").value(1));
        mockMvc.perform(get("/api/v1/teaching/growth-records").session(login("student2")).param("studentId", "3001"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_STUDENT_SELF"));
        mockMvc.perform(get("/api/v1/teaching/growth-records").session(login("teacher2")).param("studentId", "3001"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOT_CLASS_TEACHER"));
    }

    private String futureDueAt() {
        return java.time.OffsetDateTime.now(java.time.ZoneId.of("Asia/Shanghai"))
                .plusDays(10).withNano(0).toString();
    }

    private String[] mineItemIds(MockHttpSession student) throws Exception {
        MvcResult mine = mockMvc.perform(get("/api/v1/teaching/assignments/mine").session(student))
                .andExpect(status().isOk())
                .andReturn();
        String mineJson = mine.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return new String[] {
                JsonPath.read(mineJson, "$[0].items[0].batchItemId"),
                JsonPath.read(mineJson, "$[0].items[1].batchItemId")
        };
    }

    private String submissionBody(String textItemId, String branchItemId, String text) {
        return """
                {"summary":"提交说明","repoUrl":"https://github.com/aurour384/zx-campus",
                 "branchUrl":"https://github.com/aurour384/zx-campus/tree/feat/student-3001",
                 "items":[{"batchItemId":"%s","textContent":"%s"},
                          {"batchItemId":"%s","externalUrl":"https://github.com/aurour384/zx-campus/tree/feat/student-3001"}]}
                """.formatted(textItemId, text, branchItemId);
    }

    private String submitAssignment(MockHttpSession student, String batchId, String[] itemIds, String text)
            throws Exception {
        MvcResult submitted = mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/submissions")
                        .session(student).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(submissionBody(itemIds[0], itemIds[1], text)))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(submitted.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.submissionId");
    }

    @Test
    void recordingSessionConfirmsEachStudentIndependentlyAndLearnedNeedsExplicitConfirmation() throws Exception {
        MockHttpSession teacher = login("teacher");
        MvcResult recorded = mockMvc.perform(post("/api/v1/teaching/sessions/5001/records")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","plannedStartAt":"2026-12-24T09:00:00+08:00",
                                 "plannedEndAt":"2026-12-24T11:00:00+08:00","plannedContent":"计划：需求分析",
                                 "actualStartAt":"2026-12-24T09:10:00+08:00","actualEndAt":"2026-12-24T11:05:00+08:00",
                                 "actualContent":"实际：需求分析并演示原型"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.plannedContent").value("计划：需求分析"))
                .andExpect(jsonPath("$.actualContent").value("实际：需求分析并演示原型"))
                .andReturn();
        String recordId = JsonPath.read(
                recorded.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.recordId");

        mockMvc.perform(get("/api/v1/teaching/session-records/" + recordId + "/students").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].completed").value(false));

        mockMvc.perform(post("/api/v1/teaching/session-records/" + recordId + "/students/3001/completion")
                        .session(teacher).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        mockMvc.perform(get("/api/v1/teaching/session-records/" + recordId + "/students").session(teacher))
                .andExpect(jsonPath("$[0].studentId").value("3001"))
                .andExpect(jsonPath("$[0].completed").value(true))
                .andExpect(jsonPath("$[1].studentId").value("3002"))
                .andExpect(jsonPath("$[1].completed").value(false));

        mockMvc.perform(get("/api/v1/teaching/progress/students/3001").session(teacher))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learned").value(false));

        mockMvc.perform(post("/api/v1/teaching/progress/students/3001/learned")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","learned":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learned").value(true))
                .andExpect(jsonPath("$.confirmedBy").value("2001"));

        mockMvc.perform(get("/api/v1/teaching/progress/students/3002").session(teacher))
                .andExpect(jsonPath("$.learned").value(false));

        mockMvc.perform(post("/api/v1/teaching/session-records/" + recordId + "/corrections")
                        .session(teacher).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"actualContent":"实际：补讲异常流程","reason":"学生提问后补讲"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CORRECTED"))
                .andExpect(jsonPath("$.actualContent").value("实际：补讲异常流程"));

        Integer logs = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM teaching_change_log
                WHERE object_type = 'TEACHING_SESSION' AND object_id = ? AND reason = '学生提问后补讲'
                """, Integer.class, Long.parseLong(recordId));
        assertThat(logs).isEqualTo(1);
    }

    private void seedAccount(Long id, String username, String hash, String displayName, String roleCode) {
        jdbcTemplate.update("""
                INSERT INTO platform_account (id, username, password_hash, display_name, status)
                VALUES (?, ?, ?, ?, 'ACTIVE')
                """, id, username, hash, displayName);
        jdbcTemplate.update("""
                INSERT INTO platform_account_role (account_id, role_id)
                SELECT ?, id FROM platform_role WHERE code = ?
                """, id, roleCode);
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + SAMPLE_PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String createBatch(MockHttpSession session, List<String> receivers, String scope, String dueAt)
            throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/teaching/assignment-batches")
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(batchBody(receivers, scope, dueAt)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.batchId");
    }

    private String batchBody(List<String> receivers, String scope, String dueAt) {
        String ids = receivers.stream().map(id -> "\"" + id + "\"").reduce((a, b) -> a + "," + b).orElse("");
        return """
                {"classId":"1001","title":"D2 联合检查作业","taskDescription":"完成需求文档与个人分支",
                 "scopeType":"%s","dueAt":"%s",
                 "items":[{"itemCode":"REQ_DOC","itemName":"需求文档","itemType":"TEXT","required":true,"sortNo":0},
                          {"itemCode":"BRANCH","itemName":"个人分支地址","itemType":"BRANCH_URL","required":true,"sortNo":1}],
                 "receiverStudentIds":[%s]}
                """.formatted(scope, dueAt, ids);
    }

    private String createFileBatch(MockHttpSession session) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/teaching/assignment-batches")
                        .session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"classId":"1001","title":"文件交付","taskDescription":"上传本人交付文件",
                                 "scopeType":"SINGLE_STUDENT","dueAt":"%s",
                                 "items":[{"itemCode":"FILE_DOC","itemName":"交付文件","itemType":"FILE",
                                           "required":true,"sortNo":0}],
                                 "receiverStudentIds":["3001"]}
                                """.formatted(futureDueAt())))
                .andExpect(status().isCreated())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.batchId");
    }

    private String fileSubmissionBody(String fileItemId, String fileId) {
        return """
                {"summary":"文件提交","items":[{"batchItemId":"%s","fileId":"%s"}]}
                """.formatted(fileItemId, fileId);
    }

    private void publish(MockHttpSession session, String batchId) throws Exception {
        mockMvc.perform(post("/api/v1/teaching/assignment-batches/" + batchId + "/publish")
                        .session(session).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));
    }
}
