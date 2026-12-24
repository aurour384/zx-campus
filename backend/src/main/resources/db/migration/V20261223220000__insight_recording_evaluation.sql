-- 丙06 / 3.9 · I05、I04 录屏转写后评价（录屏上传与回看属丁模块，这里只做处理状态与评价服务）
CREATE TABLE insight_recording_evaluation (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    recording_id VARCHAR(128) NOT NULL COMMENT '丁模块的录屏引用',
    session_ref VARCHAR(128) NULL COMMENT '课堂场次引用',
    teaching_requirement VARCHAR(1024) NULL COMMENT '教学要求 / 教案引用',
    status VARCHAR(24) NOT NULL COMMENT 'TRANSCRIBING/TRANSCRIBE_FAILED/TRANSCRIBE_SUCCEEDED/EVAL_FAILED/EVALUATED',
    transcript_text TEXT NULL COMMENT '转写结果，转写成功后保留',
    transcript_version VARCHAR(32) NULL COMMENT '转写来源版本',
    transcript_error VARCHAR(512) NULL COMMENT '转写失败原因',
    evaluation_output TEXT NULL COMMENT '评价结果，仅在评价成功后写入',
    evaluation_version VARCHAR(32) NULL COMMENT '评价来源版本',
    evaluation_error VARCHAR(512) NULL COMMENT '最近一次评价失败原因',
    simulated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=模拟结果，0=真实调用',
    created_by VARCHAR(64) NULL COMMENT '发起人账号标识',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_recording_eval_recording (recording_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '录屏转写与评价处理状态：转写完成后才能评价';

CREATE TABLE insight_recording_evaluation_attempt (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    evaluation_id BIGINT UNSIGNED NOT NULL COMMENT '所属录屏评价记录',
    attempt_no INT NOT NULL COMMENT '第几次评价尝试，从 1 开始',
    status VARCHAR(24) NOT NULL COMMENT 'SUCCEEDED/FAILED',
    simulated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=模拟结果，0=真实调用',
    output_text TEXT NULL COMMENT '本次评价结果',
    error_message VARCHAR(512) NULL COMMENT '本次失败原因',
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_recording_eval_attempt (evaluation_id, attempt_no)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '评价尝试明细：评价失败只重试评价，不重复上传视频';
