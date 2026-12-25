-- 甲06：备课与资料确认（PRD 3.6 / A11、T03、I03）。
-- 一个班级一份备课包；资料每次上传形成一版，送审记送审版快照，老师确认记确认版快照。
-- 确认版形成后再送审产生的建议标记 late=1，只挂到新送审版，不改写确认版。
-- 版本号 V20261226100000 晚于 main 已合并的 V20261226090000（#46），避免已有库启动报「已解析迁移未应用」。
-- 本批迁移按 PR 合并顺序占用末位序号：14/17 已由 #46 使用，18 号本批未占用（丙 #43 若也改号需避开 100000）。
CREATE TABLE academic_lesson_prep (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '备课包主键',
    prep_no             VARCHAR(32)     NOT NULL COMMENT '业务编号 BP-yyyyMMdd-NNN',
    class_id            BIGINT UNSIGNED NOT NULL COMMENT '班级编号（甲02）',
    teacher_id          BIGINT UNSIGNED NOT NULL COMMENT '负责老师（甲01）',
    title               VARCHAR(120)    NOT NULL COMMENT '备课主题',
    required_types      VARCHAR(255)    NOT NULL COMMENT '必交清单 CSV：LESSON_PLAN,DOC,SLIDE,OTHER',
    status              VARCHAR(16)     NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / SUBMITTED / CONFIRMED',
    submitted_at        DATETIME(3)     NULL     COMMENT '最近送审时间',
    submitted_snapshot  TEXT            NULL     COMMENT '送审版快照：materialType -> materialId 的 JSON',
    confirmed_at        DATETIME(3)     NULL     COMMENT '确认时间',
    confirmed_snapshot  TEXT            NULL     COMMENT '确认版快照 JSON；迟到建议不覆盖',
    version             INT UNSIGNED    NOT NULL DEFAULT 0 COMMENT '内容版本号（预留；当前以唯一键 version_no + 事务保证并发，不参与乐观锁）',
    created_by          BIGINT UNSIGNED NOT NULL COMMENT '创建人',
    created_at          DATETIME(3)     NOT NULL,
    updated_by          BIGINT UNSIGNED NULL     COMMENT '最后修改人',
    updated_at          DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_prep_no (prep_no),
    UNIQUE KEY uk_prep_class (class_id),
    KEY idx_prep_teacher_status (teacher_id, status),
    CONSTRAINT ck_prep_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'CONFIRMED'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '备课包与确认状态';

CREATE TABLE academic_lesson_material (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '资料版本主键',
    prep_id       BIGINT UNSIGNED NOT NULL COMMENT '备课包编号',
    material_type VARCHAR(16)     NOT NULL COMMENT 'LESSON_PLAN / DOC / SLIDE / OTHER',
    file_id       BIGINT UNSIGNED NULL     COMMENT '文件编号（丁平台文件），空表示未挂附件',
    file_name     VARCHAR(255)    NOT NULL COMMENT '文件名或资料说明',
    version_no    INT UNSIGNED    NOT NULL COMMENT '同类型资料的版本号，从 1 递增',
    uploaded_by   BIGINT UNSIGNED NOT NULL COMMENT '上传人（教师编号）',
    uploaded_at   DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_material_version (prep_id, material_type, version_no),
    KEY idx_material_prep (prep_id, uploaded_at),
    CONSTRAINT ck_material_type CHECK (material_type IN ('LESSON_PLAN', 'DOC', 'SLIDE', 'OTHER'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '备课资料版本：每次上传新增一版，旧版保留';

CREATE TABLE academic_lesson_review (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '建议主键',
    prep_id     BIGINT UNSIGNED NOT NULL COMMENT '备课包编号',
    material_id BIGINT UNSIGNED NULL     COMMENT '建议关联的送审版资料；缺项建议为空',
    review_type VARCHAR(16)     NOT NULL COMMENT 'MISSING / QUALITY / COVERAGE',
    content     VARCHAR(500)    NOT NULL COMMENT '建议内容',
    late        TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '1=确认版形成后到达的建议，不覆盖确认版',
    created_at  DATETIME(3)     NOT NULL,
    PRIMARY KEY (id),
    KEY idx_review_prep (prep_id, created_at),
    CONSTRAINT ck_review_type CHECK (review_type IN ('MISSING', 'QUALITY', 'COVERAGE'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '备课辅助审核建议：每次建议只作用于对应送审版';

-- 甲06 菜单：避开 13（资源下发）、15/16（消息/日志）、17/18（乙 #46 预留）。
INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (19, NULL, 'teaching.lesson_prep', '备课确认', '/teaching/lesson-prep', 34, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 19), (2, 19);
