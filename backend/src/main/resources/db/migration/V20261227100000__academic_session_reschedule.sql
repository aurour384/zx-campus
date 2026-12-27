-- 甲04（D2）：调课留痕。改期时保留原时间、原教室与新时间、原因、操作人，不覆盖历史。
CREATE TABLE academic_session_reschedule (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    session_id       BIGINT UNSIGNED NOT NULL,
    class_id         BIGINT UNSIGNED NOT NULL,
    old_session_date DATE         NOT NULL,
    old_start_time   TIME         NOT NULL,
    old_end_time     TIME         NOT NULL,
    old_classroom    VARCHAR(64)  NOT NULL DEFAULT '',
    new_session_date DATE         NOT NULL,
    new_start_time   TIME         NOT NULL,
    new_end_time     TIME         NOT NULL,
    new_classroom    VARCHAR(64)  NOT NULL DEFAULT '',
    reason           VARCHAR(500) NOT NULL,
    operator         VARCHAR(64)  NOT NULL DEFAULT '',
    created_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_session_reschedule_session (session_id),
    CONSTRAINT fk_session_reschedule_session FOREIGN KEY (session_id) REFERENCES academic_session (id),
    CONSTRAINT fk_session_reschedule_class FOREIGN KEY (class_id) REFERENCES academic_class (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci
  COMMENT = '排课改期留痕（甲04：原时间与原因保留，不覆盖）';
