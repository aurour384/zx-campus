-- 乙01 / 乙04：授课、学生进度与批次期限的更正经手记录，原值、原因、处理人可查。
CREATE TABLE teaching_change_log (
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志主键',
    object_type  VARCHAR(32)     NOT NULL COMMENT 'TEACHING_SESSION / SESSION_STUDENT_STATUS / COURSE_STUDENT_PROGRESS / ASSIGNMENT_BATCH',
    object_id    BIGINT UNSIGNED NOT NULL COMMENT '业务对象编号',
    field_code   VARCHAR(64)     NOT NULL COMMENT '被更正的字段编码',
    before_value VARCHAR(500)    NULL     COMMENT '更正前原值',
    after_value  VARCHAR(500)    NULL     COMMENT '更正后现值',
    reason       VARCHAR(500)    NOT NULL COMMENT '更正原因，必填',
    operator_id  BIGINT UNSIGNED NOT NULL COMMENT '处理人',
    operated_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '处理时间',
    PRIMARY KEY (id),
    KEY idx_change_object (object_type, object_id, operated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '更正追溯日志';
