-- 丙03 / 3.18 · I11 调用追溯：尝试明细表与人工确认字段
ALTER TABLE insight_ai_invocation
    ADD COLUMN input_payload VARCHAR(4000) NULL COMMENT '调用输入内容或引用，重试时复用',
    ADD COLUMN simulated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=模拟结果，0=真实调用',
    ADD COLUMN adopted_attempt_id BIGINT UNSIGNED NULL COMMENT '人工确认采用的尝试编号',
    ADD COLUMN adopted_output VARCHAR(4000) NULL COMMENT '人工确认采用的输出内容',
    ADD COLUMN confirmed_by VARCHAR(64) NULL COMMENT '人工确认人账号标识',
    ADD COLUMN confirmed_at DATETIME(3) NULL COMMENT '人工确认时间';

CREATE TABLE insight_ai_invocation_attempt (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    invocation_id BIGINT UNSIGNED NOT NULL COMMENT '所属调用记录',
    attempt_no INT NOT NULL COMMENT '第几次尝试，从 1 开始',
    status VARCHAR(24) NOT NULL COMMENT 'SUCCEEDED/FAILED',
    simulated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=模拟结果，0=真实调用',
    output_text VARCHAR(4000) NULL COMMENT '本次结果内容',
    error_code VARCHAR(64) NULL,
    error_message VARCHAR(512) NULL,
    late_result TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=人工确认后迟到的结果，单独留存，不覆盖确认版',
    started_at DATETIME(3) NOT NULL,
    finished_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_attempt_invocation_no (invocation_id, attempt_no),
    KEY idx_ai_attempt_invocation (invocation_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'AI 调用尝试明细：重试保留各次结果与原因，迟到结果单独留存';
