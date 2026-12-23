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

    /**
     * 教师/学生账号 ID 与甲07样例（T2001/T2002、S3001/S3002）对齐；admin 为平台管理账号。
     */
    @Override
    public void run(ApplicationArguments args) {
        seed(1L, "admin", "平台管理员", "ADMIN");
        seed(2001L, "teacher", "张豪", "TEACHER");
        seed(2002L, "teacher2", "李文博", "TEACHER");
        seed(3001L, "student", "陈思宁", "STUDENT");
        seed(3002L, "student2", "周子墨", "STUDENT");
    }

    private void seed(Long accountId, String username, String displayName, String roleCode) {
        if (accountMapper.findByUsername(username) != null) {
            return;
        }
        PlatformAccount account = new PlatformAccount();
        account.setId(accountId);
        account.setUsername(username);
        account.setPasswordHash(passwordEncoder.encode(SAMPLE_PASSWORD));
        account.setDisplayName(displayName);
        account.setStatus("ACTIVE");
        accountMapper.insertAccount(account);
        accountMapper.insertAccountRole(accountId, roleCode);
    }
}
