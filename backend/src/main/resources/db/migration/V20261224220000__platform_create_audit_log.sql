-- 丁05（D3）：登录/操作审计与文件引用清理保护
CREATE TABLE platform_audit_log (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    actor_account_id BIGINT UNSIGNED NULL,
    actor_username VARCHAR(64) NULL,
    action VARCHAR(64) NOT NULL COMMENT 'LOGIN_SUCCESS/LOGIN_FAILURE/LOGOUT/FILE_UPLOAD/FILE_REFERENCE_BOUND/FILE_REFERENCE_REVOKED/FILE_CLEANUP/ROLE_SWITCH',
    target_type VARCHAR(32) NULL,
    target_id VARCHAR(64) NULL,
    result VARCHAR(16) NOT NULL COMMENT 'SUCCESS/FAILED/DENIED',
    detail VARCHAR(512) NULL,
    trace_id VARCHAR(64) NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_audit_created (created_at),
    KEY idx_audit_actor (actor_account_id, created_at),
    KEY idx_audit_target (target_type, target_id),
    KEY idx_audit_action (action, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '平台登录/操作审计日志；不记录密码、口令或文件二进制';
