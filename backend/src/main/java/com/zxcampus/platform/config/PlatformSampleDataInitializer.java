package com.zxcampus.platform.config;

import com.zxcampus.platform.entity.PlatformAccount;
import com.zxcampus.platform.mapper.PlatformAccountMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 仅 dev profile 创建联调样例账号，避免样例密码随正式迁移进入交付环境。
 */
@Component
@Profile("dev")
public class PlatformSampleDataInitializer implements ApplicationRunner {

    static final String SAMPLE_PASSWORD = "Zx@12345";

    private final PlatformAccountMapper accountMapper;
    private final PasswordEncoder passwordEncoder;

    public PlatformSampleDataInitializer(
            PlatformAccountMapper accountMapper, PasswordEncoder passwordEncoder) {
        this.accountMapper = accountMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed("admin", "平台管理员", "ADMIN");
        seed("teacher", "示例教师", "TEACHER");
        seed("student", "示例学生", "STUDENT");
    }

    private void seed(String username, String displayName, String roleCode) {
        if (accountMapper.findByUsername(username) != null) {
            return;
        }
        PlatformAccount account = new PlatformAccount();
        account.setUsername(username);
        account.setPasswordHash(passwordEncoder.encode(SAMPLE_PASSWORD));
        account.setDisplayName(displayName);
        account.setStatus("ACTIVE");
        accountMapper.insertAccount(account);
        accountMapper.insertAccountRole(account.getId(), roleCode);
    }
}
