-- 乙02：作业发布批次、接收名单与交付清单。
-- 全班与单人任务分别成行，各自保存期限；class_id、course_version_id、session_id、teacher_id、student_id 只做编号逻辑引用。
CREATE TABLE assignment_batch (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '批次主键',
    batch_no            VARCHAR(32)     NOT NULL COMMENT '业务编号 AB-yyyyMMdd-NNN',
    class_id            BIGINT UNSIGNED NOT NULL COMMENT '班级编号（甲02）',
    course_version_id   BIGINT UNSIGNED NOT NULL COMMENT '课程版本编号（甲03）',
    session_id          BIGINT UNSIGNED NULL     COMMENT '关联授课场次（甲04），可空',
    teacher_id          BIGINT UNSIGNED NOT NULL COMMENT '负责老师（甲01），审核授权依据',
    title               VARCHAR(120)    NOT NULL COMMENT '任务标题',
    task_description    TEXT            NOT NULL COMMENT '任务说明与要求',
    evaluation_criteria TEXT            NULL     COMMENT '评价标准',
    reference_repo_url  VARCHAR(500)    NULL     COMMENT '老师当次准备的参考仓库，学生提交不得复用',
    reference_material  VARCHAR(500)    NULL     COMMENT '引用的资料编号',
    independent_note    VARCHAR(500)    NULL     COMMENT '学生须独立完成的部分',
    scope_type          VARCHAR(16)     NOT NULL COMMENT 'WHOLE_CLASS / PART_SELECTION / SINGLE_STUDENT',
    receiver_count      INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '发布时接收人数快照',
    status              VARCHAR(16)     NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / PUBLISHED / CLOSED / CANCELLED',
    published_at        DATETIME(3)     NULL     COMMENT '发布时间，草稿为空',
    due_at              DATETIME(3)     NOT NULL COMMENT '本批截止时间，修改只影响本批',
    version             INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    created_by          BIGINT UNSIGNED NOT NULL COMMENT '创建人',
    created_at          DATETIME(3)     NOT NULL,
    updated_by          BIGINT UNSIGNED NULL     COMMENT '最后修改人',
    updated_at          DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_no (batch_no),
    KEY idx_batch_class_course (class_id, course_version_id),
    KEY idx_batch_teacher_status (teacher_id, status),
    KEY idx_batch_due_at (due_at),
    CONSTRAINT ck_batch_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_batch_scope CHECK (scope_type IN ('WHOLE_CLASS', 'PART_SELECTION', 'SINGLE_STUDENT'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业发布批次';

CREATE TABLE assignment_batch_receiver (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '接收记录主键',
    batch_id      BIGINT UNSIGNED NOT NULL COMMENT '批次编号',
    student_id    BIGINT UNSIGNED NOT NULL COMMENT '学生编号（甲02）',
    class_id      BIGINT UNSIGNED NOT NULL COMMENT '接收时班级快照，转班后不改写',
    received_at   DATETIME(3)     NOT NULL COMMENT '接收时间',
    revoked_at    DATETIME(3)     NULL     COMMENT '撤销接收时间，撤销不删除旧记录',
    revoke_reason VARCHAR(200)    NULL     COMMENT '撤销原因',
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_student (batch_id, student_id),
    KEY idx_receiver_student (student_id, received_at),
    CONSTRAINT fk_receiver_batch FOREIGN KEY (batch_id) REFERENCES assignment_batch (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业批次接收名单';

CREATE TABLE assignment_batch_item (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '交付项主键',
    batch_id      BIGINT UNSIGNED NOT NULL COMMENT '批次编号',
    item_code     VARCHAR(32)     NOT NULL COMMENT '交付项编码，如 REQ_DOC、BRANCH',
    item_name     VARCHAR(120)    NOT NULL COMMENT '交付项名称',
    item_type     VARCHAR(16)     NOT NULL COMMENT 'FILE / TEXT / REPO_URL / BRANCH_URL / LINK',
    required_flag TINYINT(1)      NOT NULL DEFAULT 1 COMMENT '1 必交，0 选交',
    sort_no       INT             NOT NULL DEFAULT 0 COMMENT '展示顺序',
    remark        VARCHAR(200)    NULL     COMMENT '填写说明',
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_item_code (batch_id, item_code),
    CONSTRAINT fk_item_batch FOREIGN KEY (batch_id) REFERENCES assignment_batch (id),
    CONSTRAINT ck_item_type CHECK (item_type IN ('FILE', 'TEXT', 'REPO_URL', 'BRANCH_URL', 'LINK'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业交付清单与必交项';
