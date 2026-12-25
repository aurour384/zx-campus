-- 丙03/丙06 / PRD 非功能「异步」：模型调用、转写、重试走 MySQL 任务表 + 有界线程池
-- 先返回任务编号；超时恢复、重复执行不重复写结果
CREATE TABLE insight_ai_task (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    task_type VARCHAR(32) NOT NULL COMMENT 'AI_INVOCATION/RECORDING_TRANSCRIBE/RECORDING_EVALUATION',
    biz_ref VARCHAR(64) NOT NULL COMMENT '业务记录编号：AI 调用记录 id 或录屏评价记录 id',
    task_no INT NOT NULL COMMENT '同一业务记录第几次任务，从 1 开始',
    status VARCHAR(16) NOT NULL COMMENT 'QUEUED/RUNNING/SUCCEEDED/FAILED',
    params VARCHAR(1024) NULL COMMENT '任务参数（版本号等 JSON）',
    error_code VARCHAR(64) NULL,
    error_message VARCHAR(512) NULL,
    -- 仅排队/执行中的任务持有 active_slot=biz_ref；终态置 NULL，靠唯一键保证同一业务记录最多一个在途任务（重复提交不重复执行）
    active_slot VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL,
    started_at DATETIME(3) NULL,
    timeout_at DATETIME(3) NULL COMMENT 'RUNNING 租约到期时间，过期由恢复任务置为失败（TASK_TIMEOUT）',
    finished_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_task_ref_no (task_type, biz_ref, task_no),
    UNIQUE KEY uk_ai_task_active (task_type, active_slot),
    KEY idx_ai_task_status (status, id),
    KEY idx_ai_task_running_timeout (status, timeout_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = 'AI 异步任务表：有界线程池执行、超时恢复、重复执行不重复写结果';
