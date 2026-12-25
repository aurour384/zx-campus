-- 甲05（D3）：项目库、资料版本与按分工下发；下发快照保留旧引用，不产生学生作业。
CREATE TABLE academic_project_resource (
    id BIGINT NOT NULL AUTO_INCREMENT,
    resource_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    repo_url VARCHAR(512) NULL COMMENT '参考仓库地址',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_academic_resource_code (resource_code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '项目库：参考需求、原型、参考代码地址及配套材料';

CREATE TABLE academic_resource_version (
    id BIGINT NOT NULL AUTO_INCREMENT,
    resource_id BIGINT NOT NULL,
    version_no INT UNSIGNED NOT NULL,
    checklist VARCHAR(2000) NOT NULL COMMENT '资料清单及版本核对说明',
    file_ref_ids VARCHAR(512) NULL COMMENT '丁05 平台文件引用编号列表（逗号分隔）',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_academic_resource_version (resource_id, version_no),
    CONSTRAINT fk_academic_resource_version_res FOREIGN KEY (resource_id) REFERENCES academic_project_resource (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '项目库资料版本';

CREATE TABLE academic_resource_delivery (
    id BIGINT NOT NULL AUTO_INCREMENT,
    resource_version_id BIGINT NOT NULL,
    class_id BIGINT UNSIGNED NOT NULL,
    teacher_id BIGINT UNSIGNED NOT NULL,
    course_version_id BIGINT UNSIGNED NULL,
    outline_item_id BIGINT UNSIGNED NULL,
    resource_name VARCHAR(128) NOT NULL COMMENT '下发时资料名称快照',
    version_no INT UNSIGNED NOT NULL COMMENT '下发时资料版本快照',
    repo_url VARCHAR(512) NULL COMMENT '下发时参考仓库快照',
    checklist VARCHAR(2000) NOT NULL COMMENT '下发时资料清单快照',
    file_ref_ids VARCHAR(512) NULL COMMENT '下发时文件引用快照',
    status VARCHAR(16) NOT NULL DEFAULT 'DELIVERED',
    delivered_by BIGINT NOT NULL,
    delivered_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_academic_delivery_class (class_id),
    KEY idx_academic_delivery_teacher (teacher_id),
    CONSTRAINT fk_academic_delivery_version FOREIGN KEY (resource_version_id) REFERENCES academic_resource_version (id) ON DELETE RESTRICT,
    CONSTRAINT fk_academic_delivery_class FOREIGN KEY (class_id) REFERENCES academic_class (id) ON DELETE RESTRICT,
    CONSTRAINT fk_academic_delivery_teacher FOREIGN KEY (teacher_id) REFERENCES academic_teacher (id) ON DELETE RESTRICT,
    CONSTRAINT fk_academic_delivery_by FOREIGN KEY (delivered_by) REFERENCES platform_account (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '资源下发记录：保留下发当时的资料快照，供旧批次回看';

INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (15, NULL, 'academic.resources', '项目库与资源下发', '/academic/resources', 14, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
SELECT r.id, 15 FROM platform_role r WHERE r.code = 'ADMIN';
