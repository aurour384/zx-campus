-- 丁04（D3）：消息/待办与平台页面菜单
CREATE TABLE platform_message (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    recipient_account_id BIGINT NOT NULL,
    event_key VARCHAR(128) NOT NULL,
    title VARCHAR(255) NOT NULL,
    content VARCHAR(1024) NULL,
    source_type VARCHAR(32) NULL,
    source_id VARCHAR(64) NULL,
    action_path VARCHAR(255) NULL,
    read_at DATETIME(3) NULL,
    completed_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_message_event (recipient_account_id, event_key),
    KEY idx_message_recipient_created (recipient_account_id, created_at),
    CONSTRAINT fk_message_recipient FOREIGN KEY (recipient_account_id) REFERENCES platform_account (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '消息/待办：已读不等于办结，action_path 为深链';

-- 避开甲 PR #37（V20261225090000）占用的菜单 13，本模块使用 15、16
INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (15, NULL, 'platform.messages', '消息与待办', '/platform/messages', 52, 'ENABLED'),
       (16, NULL, 'platform.audit_logs', '操作日志', '/platform/audit-logs', 53, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 15), (1, 16), (2, 15), (3, 15);
