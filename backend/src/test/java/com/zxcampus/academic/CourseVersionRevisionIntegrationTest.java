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
 * 甲03（D2）课程版本换代：真实 MySQL + 真实登录会话下验证
 * 「发布 → 修订出 4001-v2 并复制目录 → 修订稿改目录 → 发布 → 两版按名称路径对比」，
 * 以及「源版本目录有孤儿项时修订被拒绝」。
 * 只在显式指定测试库时执行（ZX_TEACHING_IT=true），避免误连开发库。
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ZX_TEACHING_IT", matches = "true")
class CourseVersionRevisionIntegrationTest {

    private static final String SAMPLE_PASSWORD = "Zx@12345";
    private static final long ADMIN_ID = 9801L;
    private static final long VERSION_V1 = 9501L;
    private static final long VERSION_ORPHAN = 9502L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private MockHttpSession admin;

    @BeforeEach
    void resetAndSeed() throws Exception {
        List<Long> versionIds = jdbcTemplate.queryForList(
                "SELECT id FROM academic_course_version WHERE version_code LIKE '9501-%' OR version_code LIKE '9502-%'",
                Long.class);
        // 自引用外键：先把两版目录的父子关系全部解开再删（9502 的项可能引用 9501 的父行）
        for (Long id : versionIds) {
            jdbcTemplate.update("UPDATE academic_course_outline_item SET parent_id = NULL WHERE course_version_id = ?", id);
        }
        for (Long id : versionIds) {
            jdbcTemplate.update("DELETE FROM academic_course_outline_item WHERE course_version_id = ?", id);
        }
        jdbcTemplate.update("DELETE FROM academic_course_version WHERE version_code LIKE '9501-%' OR version_code LIKE '9502-%'");

        jdbcTemplate.update("""
                INSERT INTO platform_account (id, username, password_hash, display_name, status)
                VALUES (?, 'revadmin', ?, '换版验证管理员', 'ACTIVE')
                ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash)
                """, ADMIN_ID, passwordEncoder.encode(SAMPLE_PASSWORD));
        jdbcTemplate.update("""
                INSERT IGNORE INTO platform_account_role (account_id, role_id)
                SELECT ?, id FROM platform_role WHERE code = 'ADMIN'
                """, ADMIN_ID);

        // 已发布 v1：阶段/课题/章/课时各一，课时 2
        jdbcTemplate.update("""
                INSERT INTO academic_course_version (id, version_code, name, status, published_at, created_at, updated_at)
                VALUES (?, '9501-v1', '换版验证课程', 'PUBLISHED', NOW(3), NOW(3), NOW(3))
                """, VERSION_V1);
        jdbcTemplate.update("""
                INSERT INTO academic_course_outline_item
                    (id, course_version_id, parent_id, level, name, core_technology, standard_hours,
                     sort_order, status, ai_reviewed, created_at, updated_at)
                VALUES (9601, 9501, NULL, 'STAGE', '阶段一', NULL, 2, 1, 'ACTIVE', 1, NOW(3), NOW(3)),
                       (9602, 9501, 9601, 'TOPIC', '课题一', 'Java', 2, 1, 'ACTIVE', 1, NOW(3), NOW(3)),
                       (9603, 9501, 9602, 'CHAPTER', '章一', NULL, 2, 1, 'ACTIVE', 1, NOW(3), NOW(3)),
                       (9604, 9501, 9603, 'LESSON', '课时一', 'Spring', 2, 1, 'ACTIVE', 1, NOW(3), NOW(3))
                """);

        // 跨版本父引用版本：子项的 parent_id 指向 9501 的课题，表外键允许但复制时无法映射到本版本，
        // 用于验证修订稿拒绝把子树挂到别的版本上
        jdbcTemplate.update("""
                INSERT INTO academic_course_version (id, version_code, name, status, published_at, created_at, updated_at)
                VALUES (?, '9502-v1', '跨版本父引用课程', 'PUBLISHED', NOW(3), NOW(3), NOW(3))
                """, VERSION_ORPHAN);
        jdbcTemplate.update("""
                INSERT INTO academic_course_outline_item
                    (id, course_version_id, parent_id, level, name, standard_hours, sort_order, status, ai_reviewed, created_at, updated_at)
                VALUES (9701, 9502, 9602, 'LESSON', '跨版本课时', 2, 1, 'ACTIVE', 1, NOW(3), NOW(3))
                """);

        admin = login("revadmin");
    }

    @Test
    void publishedVersionCanBeRevisedIntoNewDraftAndComparedByPath() throws Exception {
        // 修订：源版本必须是 PUBLISHED（种子即已发布），不经过 publish 接口，避免依赖开课/排课前置数据
        MvcResult revised = mockMvc.perform(post("/api/v1/academic/course-versions/" + VERSION_V1 + "/revisions")
                        .session(admin).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.versionCode").value("9501-v2"))
                .andExpect(jsonPath("$.sourceVersionCode").value("9501-v1"))
                .andExpect(jsonPath("$.copiedItems").value(4))
                .andReturn();
        String revisedJson = revised.getResponse().getContentAsString(StandardCharsets.UTF_8);
        String revisionId = JsonPath.read(revisedJson, "$.courseVersionId");

        // 修订稿里给「章一」追加一个课时（标准课时 1），发布后两版课时差异 +1
        String outlineJson = mockMvc.perform(get("/api/v1/academic/course-versions/" + revisionId + "/outline-items")
                        .session(admin))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<String> chapterIds = JsonPath.read(outlineJson, "$[?(@.name == '章一')].itemId");
        org.junit.jupiter.api.Assertions.assertEquals(1, chapterIds.size());
        String chapterId = chapterIds.get(0);

        mockMvc.perform(post("/api/v1/academic/course-versions/" + revisionId + "/outline-items")
                        .session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courseVersionId":"%s","parentId":"%s","level":"LESSON","name":"课时二","coreTechnology":"Redis",
                                 "standardHours":1,"sortOrder":2,"aiReviewed":true}
                                """.formatted(revisionId, chapterId)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/academic/course-versions/" + revisionId + "/publish")
                        .session(admin).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonCount").value(2))
                .andExpect(jsonPath("$.totalHours").value(3));

        // 对比：按名称路径对齐，明确报出新增（课时二）与课时差
        MvcResult compared = mockMvc.perform(get("/api/v1/academic/course-versions/" + VERSION_V1 + "/compare")
                        .param("with", revisionId).session(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.base.versionCode").value("9501-v1"))
                .andExpect(jsonPath("$.target.versionCode").value("9501-v2"))
                .andExpect(jsonPath("$.counts.added").value(1))
                .andExpect(jsonPath("$.counts.removed").value(0))
                .andExpect(jsonPath("$.counts.unchanged").value(4))
                .andExpect(jsonPath("$.hoursDelta").value(1))
                .andReturn();
        String compareJson = compared.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat((List<String>) JsonPath.read(compareJson, "$.changes[*].changeType")).containsExactly("ADDED");
        assertThat((List<String>) JsonPath.read(compareJson, "$.changes[*].name")).containsExactly("课时二");
    }

    @Test
    void orphanOutlineBlocksRevision() throws Exception {
        mockMvc.perform(post("/api/v1/academic/course-versions/" + VERSION_ORPHAN + "/revisions")
                        .session(admin).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COURSE_VERSION_OUTLINE_INVALID"));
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
