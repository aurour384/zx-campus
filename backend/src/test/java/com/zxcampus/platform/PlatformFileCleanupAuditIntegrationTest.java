package com.zxcampus.platform;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
 * 丁05：真实事务下验证受控清理被拒时 FILE_CLEANUP/DENIED 审计不会随 409 回滚丢失。
 * 与 TeachingFlowIntegrationTest 共用 CI 的独立 MySQL 服务（ZX_TEACHING_IT=true）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@EnabledIfEnvironmentVariable(named = "ZX_TEACHING_IT", matches = "true")
class PlatformFileCleanupAuditIntegrationTest {

    private static final String PASSWORD = "Zx@12345";
    private static final long ADMIN_ID = 95001L;
    private static final long FILE_ID = 95055L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetAndSeed() {
        jdbcTemplate.update("DELETE FROM platform_audit_log WHERE target_id = ?", String.valueOf(FILE_ID));
        jdbcTemplate.update("DELETE FROM platform_file_reference WHERE file_id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM platform_file_object WHERE id = ?", FILE_ID);
        jdbcTemplate.update("DELETE FROM platform_account_role WHERE account_id = ?", ADMIN_ID);
        jdbcTemplate.update("DELETE FROM platform_account WHERE id = ?", ADMIN_ID);

        jdbcTemplate.update("""
                INSERT INTO platform_account (id, username, password_hash, display_name, status)
                VALUES (?, 'audit_admin', ?, '审计测试管理员', 'ACTIVE')
                """, ADMIN_ID, passwordEncoder.encode(PASSWORD));
        jdbcTemplate.update("""
                INSERT INTO platform_account_role (account_id, role_id)
                SELECT ?, id FROM platform_role WHERE code = 'ADMIN'
                """, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO platform_file_object
                    (id, file_name, content_type, size_bytes, purpose, version_no, storage_key, uploaded_by, uploaded_at, status)
                VALUES (?, 'denied-audit.txt', 'text/plain', 12, 'LESSON_MATERIAL', 1, ?, ?, NOW(3), 'AVAILABLE')
                """, FILE_ID, "audit-denied-" + FILE_ID, ADMIN_ID);
        jdbcTemplate.update("""
                INSERT INTO platform_file_reference
                    (file_id, version_no, module, business_type, business_id, bound_by, bound_at)
                VALUES (?, 1, 'teaching', 'ASSIGNMENT', '95001', ?, NOW(3))
                """, FILE_ID, ADMIN_ID);
    }

    @Test
    void cleanupDeniedAuditPersistsAfterRollback() throws Exception {
        MockHttpSession admin = login("audit_admin");

        mockMvc.perform(delete("/api/v1/platform/files/" + FILE_ID).session(admin).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FILE_REFERENCED"));

        Integer deniedLogs = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM platform_audit_log
                WHERE action = 'FILE_CLEANUP' AND result = 'DENIED' AND target_id = ?
                """, Integer.class, String.valueOf(FILE_ID));
        assertThat(deniedLogs).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM platform_file_object WHERE id = ?", String.class, FILE_ID))
                .isEqualTo("AVAILABLE");
    }

    private MockHttpSession login(String username) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }
}
