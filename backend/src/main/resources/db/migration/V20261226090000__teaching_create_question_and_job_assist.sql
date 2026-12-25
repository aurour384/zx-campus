-- 乙06 课堂疑问与跟进、乙07 平台招聘岗位与本人求职材料（D4）
-- 只建教学域表：课程版本、场次、作品均在原业务表，按编号引用，不加跨模块外键。
CREATE TABLE teaching_class_question (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '疑问主键',
    class_id          BIGINT UNSIGNED NOT NULL COMMENT '提问时学生所在班级快照',
    course_version_id BIGINT UNSIGNED NULL     COMMENT '课程版本编号，便于备课从疑问返回原课',
    session_id        BIGINT UNSIGNED NULL     COMMENT '甲04 场次编号，可空（课后按知识点记录）',
    knowledge_point   VARCHAR(200)    NULL     COMMENT '知识点，可空',
    student_id        BIGINT UNSIGNED NOT NULL COMMENT '提问学生编号，服务端会话取得',
    content           TEXT            NOT NULL COMMENT '疑问内容',
    status            VARCHAR(16)     NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN 待跟进 / FOLLOWED 已跟进',
    created_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_question_class (class_id, created_at),
    KEY idx_question_student (student_id, created_at),
    KEY idx_question_course (course_version_id, created_at),
    KEY idx_question_session (session_id, created_at),
    CONSTRAINT ck_question_status CHECK (status IN ('OPEN', 'FOLLOWED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '课堂疑问：仅本人、负责老师及授权管理者可查；与评教开关无关';

CREATE TABLE teaching_question_followup (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '跟进记录主键',
    question_id BIGINT UNSIGNED NOT NULL COMMENT '疑问编号',
    teacher_id  BIGINT UNSIGNED NOT NULL COMMENT '跟进老师，须为该班负责老师',
    content     TEXT            NOT NULL COMMENT '跟进意见',
    created_at  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_followup_question (question_id, created_at),
    CONSTRAINT fk_followup_question FOREIGN KEY (question_id) REFERENCES teaching_class_question (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '疑问跟进：追加记录，不覆盖原疑问';

CREATE TABLE teaching_job_position (
    id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '岗位主键',
    title              VARCHAR(128)    NOT NULL COMMENT '岗位名称',
    source             VARCHAR(128)    NOT NULL COMMENT '岗位来源（平台维护，不依赖企业入驻）',
    duties             TEXT            NOT NULL COMMENT '岗位职责',
    skill_requirements TEXT            NOT NULL COMMENT '技能要求',
    status             VARCHAR(16)     NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED 可匹配 / DISABLED 已撤下',
    created_by         BIGINT UNSIGNED NULL     COMMENT '维护人账号编号',
    created_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    KEY idx_job_position_status (status, updated_at),
    CONSTRAINT ck_job_position_status CHECK (status IN ('ENABLED', 'DISABLED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '平台招聘岗位：由管理者维护来源、职责和技能要求';

CREATE TABLE teaching_job_material (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '求职材料选择主键',
    student_id    BIGINT UNSIGNED NOT NULL COMMENT '学生编号，服务端会话取得',
    material_type VARCHAR(24)     NOT NULL COMMENT 'COURSE_PROGRESS 课程进度 / SUBMISSION 作品提交',
    ref_id        VARCHAR(64)     NOT NULL COMMENT '课程版本编号或提交编号',
    label         VARCHAR(255)    NOT NULL COMMENT '核对时展示的材料名称快照',
    removed_at    DATETIME(3)     NULL     COMMENT '移除时间，非空表示已从本次选择中移除',
    created_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_job_material_ref (student_id, material_type, ref_id),
    KEY idx_job_material_student (student_id, removed_at),
    CONSTRAINT ck_job_material_type CHECK (material_type IN ('COURSE_PROGRESS', 'SUBMISSION'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '求职材料选择：只允许本人课程进度与本人作品，可移除';

INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (14, NULL, 'teaching.questions', '课堂疑问', '/teaching/questions', 16, 'ENABLED'),
       (17, NULL, 'teaching.job_assistance', '求职材料与岗位', '/teaching/job-assistance', 17, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 14), (2, 14), (3, 14), (1, 17), (3, 17);
