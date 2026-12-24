-- 丙04 / 3.17 · I01、I06 智能体与技能目录、单项版本测试
CREATE TABLE insight_ai_skill (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    agent_code VARCHAR(64) NOT NULL COMMENT '所属智能体编码',
    agent_name VARCHAR(128) NOT NULL COMMENT '所属智能体名称',
    skill_code VARCHAR(64) NOT NULL COMMENT '技能编码',
    name VARCHAR(128) NOT NULL COMMENT '技能名称',
    purpose VARCHAR(512) NOT NULL COMMENT '用途',
    allowed_materials VARCHAR(512) NULL COMMENT '可用材料',
    return_target VARCHAR(255) NULL COMMENT '返回位置（输出去向）',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_skill_code (skill_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '智能体与技能目录';

CREATE TABLE insight_ai_skill_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    skill_id BIGINT UNSIGNED NOT NULL COMMENT '所属技能',
    version VARCHAR(32) NOT NULL COMMENT '版本号',
    status VARCHAR(24) NOT NULL COMMENT 'DRAFT/TEST_PASSED/TEST_FAILED/PUBLISHED/DISABLED',
    config_text VARCHAR(4000) NULL COMMENT '版本配置说明',
    test_output VARCHAR(4000) NULL COMMENT '最近一次单项测试结果',
    test_failure_reason VARCHAR(512) NULL COMMENT '最近一次单项测试失败原因',
    tested_by VARCHAR(64) NULL COMMENT '测试人账号标识',
    tested_at DATETIME(3) NULL COMMENT '最近一次测试时间',
    simulated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=模拟结果，0=真实调用',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_skill_version (skill_id, version),
    KEY idx_ai_skill_version_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '技能版本：草稿、单项版本测试、发布与停用状态';
