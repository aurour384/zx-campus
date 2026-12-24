-- 丙05 / 3.17 · I09、I10 编排、联调、发布与停用
CREATE TABLE insight_ai_workflow (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    workflow_code VARCHAR(64) NOT NULL COMMENT '编排编码',
    name VARCHAR(128) NOT NULL COMMENT '编排名称',
    purpose VARCHAR(512) NOT NULL COMMENT '用途',
    scene VARCHAR(128) NULL COMMENT '所属业务流程，如 课程维护、备课',
    status VARCHAR(24) NOT NULL COMMENT 'DRAFT/VERIFIED/VERIFY_FAILED/PUBLISHED/DISABLED',
    verified_by VARCHAR(64) NULL COMMENT '联调测试人',
    verified_at DATETIME(3) NULL COMMENT '联调时间',
    verify_message VARCHAR(1024) NULL COMMENT '联调失败原因或说明',
    published_by VARCHAR(64) NULL COMMENT '发布人（与联调测试人独立）',
    published_at DATETIME(3) NULL COMMENT '发布时间',
    disabled_by VARCHAR(64) NULL COMMENT '停用人',
    disabled_at DATETIME(3) NULL COMMENT '停用时间',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_workflow_code (workflow_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'AI 能力编排：步骤引用已验证的技能版本';

CREATE TABLE insight_ai_workflow_step (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    workflow_id BIGINT UNSIGNED NOT NULL COMMENT '所属编排',
    step_order INT NOT NULL COMMENT '调用顺序，从 1 开始',
    skill_code VARCHAR(64) NOT NULL COMMENT '技能编码',
    skill_version VARCHAR(32) NOT NULL COMMENT '技能版本',
    input_source VARCHAR(255) NOT NULL COMMENT '本步读取的资料',
    output_target VARCHAR(255) NOT NULL COMMENT '本步输出去向',
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_workflow_step (workflow_id, step_order)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'AI 编排步骤：调用顺序、技能版本、读取资料与输出去向';
