-- 乙01：实际授课记录、逐人本节完成、课程已学确认。
-- 课表计划由甲04 场次保存，这里另存计划快照与实际记录，二者分别保留；
-- session_id、class_id、course_version_id、teacher_id、student_id 只做编号逻辑引用，不建跨模块外键。
CREATE TABLE teaching_session_record (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '实际授课记录主键',
    session_id        BIGINT UNSIGNED NOT NULL COMMENT '甲04 场次编号',
    class_id          BIGINT UNSIGNED NOT NULL COMMENT '班级编号（甲02）',
    course_version_id BIGINT UNSIGNED NOT NULL COMMENT '课程版本编号（甲03）',
    teacher_id        BIGINT UNSIGNED NOT NULL COMMENT '实际授课老师（甲01）',
    planned_start_at  DATETIME(3)     NULL     COMMENT '计划开始时间快照',
    planned_end_at    DATETIME(3)     NULL     COMMENT '计划结束时间快照',
    planned_content   VARCHAR(500)    NULL     COMMENT '计划授课内容快照',
    actual_start_at   DATETIME(3)     NOT NULL COMMENT '实际开始时间',
    actual_end_at     DATETIME(3)     NOT NULL COMMENT '实际结束时间',
    actual_content    TEXT            NOT NULL COMMENT '实际授课内容与进度',
    progress_note     VARCHAR(500)    NULL     COMMENT '进度说明或例外',
    status            VARCHAR(16)     NOT NULL DEFAULT 'RECORDED' COMMENT 'RECORDED / CORRECTED',
    version           INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    created_by        BIGINT UNSIGNED NOT NULL COMMENT '创建人（教师编号）',
    created_at        DATETIME(3)     NOT NULL,
    updated_by        BIGINT UNSIGNED NULL     COMMENT '最后修改人',
    updated_at        DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_session_record_session (session_id),
    KEY idx_session_record_class (class_id, actual_start_at),
    CONSTRAINT ck_session_record_status CHECK (status IN ('RECORDED', 'CORRECTED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '实际授课记录：计划与实际分别保留';

CREATE TABLE teaching_session_student_status (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '本节学生状态主键',
    record_id      BIGINT UNSIGNED NOT NULL COMMENT '实际授课记录编号',
    session_id     BIGINT UNSIGNED NOT NULL COMMENT '冗余：场次编号',
    class_id       BIGINT UNSIGNED NOT NULL COMMENT '冗余：班级编号快照',
    student_id     BIGINT UNSIGNED NOT NULL COMMENT '学生编号（甲02）',
    completed_flag TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '1 本节完成，0 未确认',
    completed_by   BIGINT UNSIGNED NULL     COMMENT '确认老师',
    completed_at   DATETIME(3)     NULL     COMMENT '确认时间',
    updated_at     DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_record_student (record_id, student_id),
    KEY idx_session_student (session_id, student_id),
    CONSTRAINT fk_session_student_record FOREIGN KEY (record_id) REFERENCES teaching_session_record (id),
    CONSTRAINT ck_session_student_completed CHECK (completed_flag IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '逐人本节完成情况：多数人确认不影响未确认者';

CREATE TABLE teaching_course_student_progress (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '课程进度主键',
    class_id          BIGINT UNSIGNED NOT NULL COMMENT '班级编号',
    course_version_id BIGINT UNSIGNED NOT NULL COMMENT '课程版本编号',
    student_id        BIGINT UNSIGNED NOT NULL COMMENT '学生编号',
    learned_flag      TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '1 负责老师已明确确认课程已学',
    learned_at        DATETIME(3)     NULL     COMMENT '确认已学时间',
    confirmed_by      BIGINT UNSIGNED NULL     COMMENT '确认老师（甲01）',
    source_record_id  BIGINT UNSIGNED NULL     COMMENT '依据的授课记录，可空',
    updated_at        DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_progress_student (class_id, course_version_id, student_id),
    KEY idx_progress_student (student_id),
    CONSTRAINT fk_progress_source_record FOREIGN KEY (source_record_id) REFERENCES teaching_session_record (id),
    CONSTRAINT ck_progress_learned CHECK (learned_flag IN (0, 1))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '课程已学：只由负责老师明确确认';
