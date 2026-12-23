-- 知行课堂 · teaching 域表结构草案（D1：乙02 发布批次与接收名单、乙03 提交版本、乙04 审核字段）
-- 状态：草案，非正式迁移。已在 MySQL Community Server 8.4.6 空库执行成功（建出 7 张表），
--   并通过 Flyway 迁移与 8 个用例验证，结果见 docs/teaching/验证记录_D1.md。
--   正式合入仍需按规范拆分为下列命名的脚本，不直接以本文件作为迁移登记。
-- 合入方式：按《开发与代码提交规范》2.4 拆分为
--   backend/src/main/resources/db/migration/VyyyyMMddHHmmss__teaching_*.sql
--   拆分时每个脚本只含一张表的变更，合并前核对版本号顺序。
-- 编码：UTF-8 / LF。时间列一律存 UTC，接口输出含偏移的 ISO 8601。
-- 跨模块编号（class_id、course_version_id、session_id、teacher_id、student_id）只做逻辑引用，
-- 不建跨模块外键；本域内部用外键保证引用完整性。

-- 1. 作业发布批次（乙02）
CREATE TABLE assignment_batch (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '批次主键',
    batch_no            VARCHAR(32)     NOT NULL COMMENT '业务编号 AB-yyyyMMdd-NNN',
    class_id            BIGINT UNSIGNED NOT NULL COMMENT '班级编号（academic 域，只读引用）',
    course_version_id   BIGINT UNSIGNED NOT NULL COMMENT '课程版本编号（academic 域）',
    session_id          BIGINT UNSIGNED NULL     COMMENT '关联授课场次（academic 域），可空',
    teacher_id          BIGINT UNSIGNED NOT NULL COMMENT '负责老师，审核与退回的授权依据',
    title               VARCHAR(120)    NOT NULL COMMENT '任务标题',
    task_description    TEXT            NOT NULL COMMENT '任务说明与要求',
    evaluation_criteria TEXT            NULL     COMMENT '评价标准',
    reference_repo_url  VARCHAR(500)    NULL     COMMENT '老师当次准备的参考仓库，学生提交不得复用',
    reference_material  VARCHAR(500)    NULL     COMMENT '引用的资料编号（academic 资源下发）',
    independent_note    VARCHAR(500)    NULL     COMMENT '学生须独立完成的部分',
    scope_type          VARCHAR(16)     NOT NULL COMMENT 'WHOLE_CLASS / PART_SELECTION / SINGLE_STUDENT',
    receiver_count      INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '发布时接收人数快照',
    status              VARCHAR(16)     NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / PUBLISHED / CLOSED / CANCELLED',
    published_at        DATETIME(3)     NULL     COMMENT '发布时间，草稿为空',
    due_at              DATETIME(3)     NOT NULL COMMENT '本批截止时间，修改只影响本批',
    version             INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '乐观锁版本，防并发改期限覆盖',
    created_by          BIGINT UNSIGNED NOT NULL COMMENT '创建人',
    created_at          DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_by          BIGINT UNSIGNED NULL     COMMENT '最后修改人',
    updated_at          DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_no (batch_no),
    KEY idx_batch_class_course (class_id, course_version_id),
    KEY idx_batch_teacher_status (teacher_id, status),
    KEY idx_batch_due_at (due_at),
    CONSTRAINT ck_batch_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_batch_scope CHECK (scope_type IN ('WHOLE_CLASS', 'PART_SELECTION', 'SINGLE_STUDENT'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业发布批次';

-- 2. 发布接收名单（乙02）
CREATE TABLE assignment_batch_receiver (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '接收记录主键',
    batch_id      BIGINT UNSIGNED NOT NULL COMMENT '批次编号',
    student_id    BIGINT UNSIGNED NOT NULL COMMENT '学生编号（academic 域）',
    class_id      BIGINT UNSIGNED NOT NULL COMMENT '接收时班级快照，转班后不改写',
    received_at   DATETIME(3)     NOT NULL COMMENT '接收时间，学生待交列表按此排序',
    revoked_at    DATETIME(3)     NULL     COMMENT '撤销接收时间，撤销不删除旧记录',
    revoke_reason VARCHAR(200)    NULL     COMMENT '撤销原因',
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_student (batch_id, student_id),
    KEY idx_receiver_student (student_id, received_at),
    CONSTRAINT fk_receiver_batch FOREIGN KEY (batch_id) REFERENCES assignment_batch (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业批次接收名单';

-- 3. 交付清单与必交项（乙02 定义，乙03 校验）
CREATE TABLE assignment_batch_item (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '交付项主键',
    batch_id      BIGINT UNSIGNED NOT NULL COMMENT '批次编号',
    item_code     VARCHAR(32)     NOT NULL COMMENT '交付项编码，如 REQ_DOC、PROTOTYPE、BRANCH',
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

-- 4. 提交版本（乙03 提交、乙04 审核结果落到 status）
CREATE TABLE assignment_submission (
    id                     BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '提交主键（一个版本一行）',
    batch_id               BIGINT UNSIGNED NOT NULL COMMENT '批次编号',
    student_id             BIGINT UNSIGNED NOT NULL COMMENT '学生编号，服务端会话取得',
    class_id               BIGINT UNSIGNED NOT NULL COMMENT '提交时班级快照',
    version_no             INT UNSIGNED    NOT NULL COMMENT '提交版本，从 1 起，补交追加',
    status                 VARCHAR(16)     NOT NULL DEFAULT 'SUBMITTED' COMMENT 'SUBMITTED / RETURNED / PASSED',
    submitted_at           DATETIME(3)     NOT NULL COMMENT '提交时间，首次批改耗时起点',
    first_submission_flag  TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '1 为该生该批首次提交',
    previous_submission_id BIGINT UNSIGNED NULL     COMMENT '被补交的上一版本',
    summary                TEXT            NULL     COMMENT '学生提交说明',
    repo_url               VARCHAR(500)    NULL     COMMENT '个人仓库地址',
    branch_url             VARCHAR(500)    NULL     COMMENT '个人分支地址',
    snapshot_saved         TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '1 已留存快照；0 时界面须如实显示仅记录分支地址',
    snapshot_note          VARCHAR(200)    NULL     COMMENT '快照说明',
    latest_review_id       BIGINT UNSIGNED NULL     COMMENT '最新审核记录，历史结论见 submission_review',
    created_at             DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at             DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_batch_student_version (batch_id, student_id, version_no),
    KEY idx_submission_batch_status (batch_id, status),
    KEY idx_submission_student (student_id, submitted_at),
    CONSTRAINT fk_submission_batch FOREIGN KEY (batch_id) REFERENCES assignment_batch (id),
    CONSTRAINT fk_submission_previous FOREIGN KEY (previous_submission_id) REFERENCES assignment_submission (id),
    CONSTRAINT ck_submission_status CHECK (status IN ('SUBMITTED', 'RETURNED', 'PASSED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业提交版本';

-- 5. 本次提交的交付项内容（乙03）
CREATE TABLE assignment_submission_item (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '提交项主键',
    submission_id BIGINT UNSIGNED NOT NULL COMMENT '提交编号',
    batch_item_id BIGINT UNSIGNED NOT NULL COMMENT '对应交付项',
    item_type     VARCHAR(16)     NOT NULL COMMENT 'FILE / TEXT / REPO_URL / BRANCH_URL / LINK',
    text_content  TEXT            NULL     COMMENT '文本类内容',
    file_id       VARCHAR(64)     NULL     COMMENT '丁平台文件编号，字符串（与丁05 接口样例如 "1001" 一致），写入前校验归属',
    external_url  VARCHAR(500)    NULL     COMMENT '仓库或分支地址',
    missing_flag  TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '1 表示本次未提供；必交项提交时不允许为 1',
    sort_no       INT             NOT NULL DEFAULT 0 COMMENT '展示顺序',
    PRIMARY KEY (id),
    UNIQUE KEY uk_submission_item (submission_id, batch_item_id),
    CONSTRAINT fk_submission_item_submission FOREIGN KEY (submission_id) REFERENCES assignment_submission (id),
    CONSTRAINT fk_submission_item_batch_item FOREIGN KEY (batch_item_id) REFERENCES assignment_batch_item (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '提交的交付项内容';

-- 6. 审核记录（乙04；丙01 直接读此表算首次批改耗时与通过人数，不复制作业状态）
CREATE TABLE submission_review (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '审核记录主键',
    submission_id    BIGINT UNSIGNED NOT NULL COMMENT '结论只作用于该版本',
    batch_id         BIGINT UNSIGNED NOT NULL COMMENT '冗余：批次编号',
    student_id       BIGINT UNSIGNED NOT NULL COMMENT '冗余：学生编号',
    version_no       INT UNSIGNED    NOT NULL COMMENT '冗余：提交版本',
    reviewer_id      BIGINT UNSIGNED NOT NULL COMMENT '审核人，必须是该批负责老师',
    decision         VARCHAR(16)     NOT NULL COMMENT 'PASSED / RETURNED',
    comment          TEXT            NOT NULL COMMENT '退回须写具体问题与需补齐材料；通过写评价',
    required_fix     TEXT            NULL     COMMENT '退回时需补齐的材料',
    round_no         INT UNSIGNED    NOT NULL DEFAULT 1 COMMENT '同一版本的第几次结论，改判递增',
    reviewed_at      DATETIME(3)     NOT NULL COMMENT '结论时间',
    superseded_by_id BIGINT UNSIGNED NULL     COMMENT '被改判时指向新结论，旧行不覆盖',
    superseded_at    DATETIME(3)     NULL     COMMENT '被改判时间',
    created_at       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_submission_round (submission_id, round_no),
    KEY idx_review_batch_reviewed (batch_id, reviewed_at),
    KEY idx_review_batch_student (batch_id, student_id),
    CONSTRAINT fk_review_submission FOREIGN KEY (submission_id) REFERENCES assignment_submission (id),
    CONSTRAINT ck_review_decision CHECK (decision IN ('PASSED', 'RETURNED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '作业审核记录';

-- 7. 更正追溯（乙01 授课与进度更正、乙04 期限修改共用）
CREATE TABLE teaching_change_log (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志主键',
    object_type VARCHAR(32)     NOT NULL COMMENT 'TEACHING_SESSION / SESSION_STUDENT_STATUS / COURSE_STUDENT_PROGRESS / ASSIGNMENT_BATCH',
    object_id   BIGINT UNSIGNED NOT NULL COMMENT '业务对象编号',
    field_code  VARCHAR(64)     NOT NULL COMMENT '被更正的字段编码',
    before_value VARCHAR(500)   NULL     COMMENT '更正前原值',
    after_value VARCHAR(500)    NULL     COMMENT '更正后现值',
    reason      VARCHAR(500)    NOT NULL COMMENT '更正原因，必填',
    operator_id BIGINT UNSIGNED NOT NULL COMMENT '处理人',
    operated_at DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '处理时间',
    PRIMARY KEY (id),
    KEY idx_change_object (object_type, object_id, operated_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '更正追溯日志';
