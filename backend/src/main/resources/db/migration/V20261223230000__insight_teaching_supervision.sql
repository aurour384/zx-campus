-- 丙02 / 3.14 · A17、A18、T12 教学监督与改进
CREATE TABLE insight_teaching_issue (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    scope_type VARCHAR(24) NOT NULL COMMENT '教学档案入口：COURSE/TEACHER/CLASS/STUDENT',
    scope_ref VARCHAR(128) NOT NULL COMMENT '课程/老师/班级/学生标识',
    title VARCHAR(128) NOT NULL COMMENT '问题标题',
    description VARCHAR(1024) NULL COMMENT '问题说明',
    record_type VARCHAR(32) NOT NULL COMMENT '关联原记录类型：LESSON_PLAN/TEACHING_RECORD/SUBMISSION_VERSION/FEEDBACK',
    record_ref VARCHAR(128) NOT NULL COMMENT '关联原记录编号（由甲/乙/丁模块提供）',
    teacher_id VARCHAR(64) NOT NULL COMMENT '负责老师',
    requirement VARCHAR(1024) NOT NULL COMMENT '改进要求',
    status VARCHAR(24) NOT NULL COMMENT 'ASSIGNED/EVIDENCE_SUBMITTED/CLOSED',
    created_by VARCHAR(64) NOT NULL COMMENT '指派的管理者',
    follow_up_reason VARCHAR(1024) NULL COMMENT '最近一次继续跟进的原因，保留上次证据',
    closed_by VARCHAR(64) NULL COMMENT '办结确认人',
    closed_at DATETIME(3) NULL COMMENT '办结时间',
    close_type VARCHAR(24) NULL COMMENT 'IMPROVED/NO_IMPROVEMENT 办结方式',
    close_note VARCHAR(1024) NULL COMMENT '办结记录或无需改进说明',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_teaching_issue_scope (scope_type, scope_ref),
    KEY idx_teaching_issue_teacher (teacher_id),
    KEY idx_teaching_issue_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '教学监督问题：关联原记录、指派负责老师、改进要求与办结核对';

CREATE TABLE insight_teaching_evidence (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    issue_id BIGINT UNSIGNED NOT NULL COMMENT '所属问题',
    evidence_type VARCHAR(32) NOT NULL COMMENT 'REVISED_LESSON_PLAN/LESSON_RECORD/TUTORING_NOTE',
    evidence_ref VARCHAR(128) NOT NULL COMMENT '修订教案/授课记录/辅导说明的引用（由甲/乙/丁模块提供）',
    description VARCHAR(1024) NULL COMMENT '落实说明',
    submitted_by VARCHAR(64) NOT NULL COMMENT '提交老师',
    outcome VARCHAR(24) NOT NULL COMMENT 'PENDING/ACCEPTED/NOT_ACCEPTED 复核结果',
    submitted_at DATETIME(3) NOT NULL,
    reviewed_at DATETIME(3) NULL COMMENT '复核时间',
    PRIMARY KEY (id),
    KEY idx_teaching_evidence_issue (issue_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '改进证据：提交说明不自动办结；继续跟进时保留上次证据及原因';
