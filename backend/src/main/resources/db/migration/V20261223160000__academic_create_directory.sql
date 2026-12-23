-- 甲01 / 甲02 · 教师档案、学生档案、班级与名册（D1 建档与编号对齐）
CREATE TABLE academic_teacher (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    employee_no VARCHAR(32) NOT NULL COMMENT '工号，重名时按工号区分',
    name VARCHAR(64) NOT NULL,
    account_id VARCHAR(64) NULL COMMENT '丁02 账号标识，先核对再绑定',
    teaching_direction VARCHAR(255) NULL COMMENT '任教方向，仅表示方向不代表权限',
    qualification VARCHAR(255) NULL,
    phone VARCHAR(32) NULL,
    email VARCHAR(128) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_teacher_employee_no (employee_no),
    UNIQUE KEY uk_teacher_account_id (account_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '教师档案：任教方向与账号绑定分开保存';

CREATE TABLE academic_class (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    class_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    head_teacher_id BIGINT UNSIGNED NULL COMMENT '班主任，由班级指定',
    course_version_id BIGINT UNSIGNED NULL COMMENT '绑定的课程版本，换版后旧班仍查原版本',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_class_code (class_code),
    KEY idx_class_head_teacher (head_teacher_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '班级档案：班主任与课程版本引用';

CREATE TABLE academic_student (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    student_no VARCHAR(32) NOT NULL,
    name VARCHAR(64) NOT NULL,
    major VARCHAR(128) NULL,
    phone VARCHAR(32) NULL,
    email VARCHAR(128) NULL,
    account_id VARCHAR(64) NULL COMMENT '丁02 账号标识',
    class_id BIGINT UNSIGNED NULL COMMENT '当前班级，转班只改此值，不改旧教学与提交记录',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_student_no (student_no),
    UNIQUE KEY uk_student_account_id (account_id),
    KEY idx_student_class (class_id),
    CONSTRAINT fk_student_class FOREIGN KEY (class_id) REFERENCES academic_class (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '学生学籍与当前班级';
