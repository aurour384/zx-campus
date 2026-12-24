-- 甲03 / 甲04 · 课程四级目录与整稿发布、培养计划、教师分工与排课（D2）
CREATE TABLE academic_course_version (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    version_code VARCHAR(64) NOT NULL COMMENT '课程版本编码，如 4001/4002',
    name VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PUBLISHED/ARCHIVED',
    published_at DATETIME(3) NULL COMMENT '整稿发布时间，发布后目录不可改写',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_course_version_code (version_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '课程版本：整稿发布后旧班仍按原版本查看教学内容';

CREATE TABLE academic_course_outline_item (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    course_version_id BIGINT UNSIGNED NOT NULL,
    parent_id BIGINT UNSIGNED NULL COMMENT '上一级目录项，空表示阶段',
    level VARCHAR(16) NOT NULL COMMENT 'STAGE/TOPIC/CHAPTER/LESSON',
    name VARCHAR(128) NOT NULL,
    core_technology VARCHAR(255) NULL,
    standard_hours INT UNSIGNED NOT NULL COMMENT '标准课时，正整数，按目录汇总',
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED，发布时排除停用项',
    ai_reviewed TINYINT(1) NOT NULL DEFAULT 1 COMMENT '1=已人工核对，0=未经核对的 AI 课题（发布时排除）',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_outline_parent_name (course_version_id, parent_id, name),
    KEY idx_outline_version (course_version_id, level, sort_order),
    CONSTRAINT fk_outline_version FOREIGN KEY (course_version_id) REFERENCES academic_course_version (id),
    CONSTRAINT fk_outline_parent FOREIGN KEY (parent_id) REFERENCES academic_course_outline_item (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '课程四级目录：阶段、专题、章节、课题';

CREATE TABLE academic_training_plan (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    class_id BIGINT UNSIGNED NOT NULL,
    course_version_id BIGINT UNSIGNED NOT NULL,
    name VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/ARCHIVED，换版保留旧计划',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_training_plan_class_version (class_id, course_version_id),
    KEY idx_training_plan_version (course_version_id),
    CONSTRAINT fk_training_plan_class FOREIGN KEY (class_id) REFERENCES academic_class (id),
    CONSTRAINT fk_training_plan_version FOREIGN KEY (course_version_id) REFERENCES academic_course_version (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '班级培养计划：绑定班级与已发布的课程版本';

CREATE TABLE academic_teaching_assignment (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    training_plan_id BIGINT UNSIGNED NOT NULL,
    course_version_id BIGINT UNSIGNED NOT NULL,
    outline_item_id BIGINT UNSIGNED NOT NULL COMMENT '分工到的课题',
    teacher_id BIGINT UNSIGNED NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/REVOKED，撤销分工不改写已授场次',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_assignment_plan_item_teacher (training_plan_id, outline_item_id, teacher_id),
    KEY idx_assignment_teacher (teacher_id),
    CONSTRAINT fk_assignment_plan FOREIGN KEY (training_plan_id) REFERENCES academic_training_plan (id),
    CONSTRAINT fk_assignment_version FOREIGN KEY (course_version_id) REFERENCES academic_course_version (id),
    CONSTRAINT fk_assignment_outline FOREIGN KEY (outline_item_id) REFERENCES academic_course_outline_item (id),
    CONSTRAINT fk_assignment_teacher FOREIGN KEY (teacher_id) REFERENCES academic_teacher (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '教师分工：在课程版本内按课题分配教学范围';

CREATE TABLE academic_session (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    training_plan_id BIGINT UNSIGNED NOT NULL,
    class_id BIGINT UNSIGNED NOT NULL,
    teacher_id BIGINT UNSIGNED NOT NULL,
    outline_item_id BIGINT UNSIGNED NOT NULL,
    classroom VARCHAR(64) NOT NULL,
    session_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'SCHEDULED' COMMENT 'SCHEDULED/COMPLETED/CANCELLED',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_session_date_class (session_date, class_id),
    KEY idx_session_date_teacher (session_date, teacher_id),
    KEY idx_session_date_classroom (session_date, classroom),
    CONSTRAINT fk_session_plan FOREIGN KEY (training_plan_id) REFERENCES academic_training_plan (id),
    CONSTRAINT fk_session_class FOREIGN KEY (class_id) REFERENCES academic_class (id),
    CONSTRAINT fk_session_teacher FOREIGN KEY (teacher_id) REFERENCES academic_teacher (id),
    CONSTRAINT fk_session_outline FOREIGN KEY (outline_item_id) REFERENCES academic_course_outline_item (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '排课场次：同日时段重叠且班级、教师、教室任一相同时拒绝，首尾相接允许';
