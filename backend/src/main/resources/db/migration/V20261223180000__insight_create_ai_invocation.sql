-- 丙03 / 3.18 · I11 统一调用记录（insight 模块自有表，首期先建主表；尝试明细随丙03 增补）
CREATE TABLE insight_ai_invocation (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    biz_type VARCHAR(64) NOT NULL COMMENT '业务对象类型，如 LESSON_PLAN、ASSIGNMENT_SUBMISSION',
    biz_id VARCHAR(128) NOT NULL COMMENT '业务对象编号',
    capability_code VARCHAR(64) NOT NULL COMMENT '能力编码，如 LESSON_PLAN_REVIEW、SCREENING_TRANSCRIBE',
    capability_version VARCHAR(32) NOT NULL COMMENT '执行时的能力版本',
    input_version VARCHAR(64) NULL COMMENT '输入资料版本，如教案送审版',
    initiator_id VARCHAR(64) NOT NULL COMMENT '发起人账号标识',
    status VARCHAR(24) NOT NULL COMMENT 'PENDING/PROCESSING/SUCCEEDED/FAILED/MANUAL_HANDLED',
    result_target VARCHAR(255) NULL COMMENT '输出去向，如原业务记录字段',
    error_code VARCHAR(64) NULL,
    error_message VARCHAR(512) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_ai_invocation_biz (biz_type, biz_id),
    KEY idx_ai_invocation_status (status),
    KEY idx_ai_invocation_capability (capability_code, capability_version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'AI 调用记录：关联业务对象、发起人、资料版本、能力版本、处理状态与输出去向';
