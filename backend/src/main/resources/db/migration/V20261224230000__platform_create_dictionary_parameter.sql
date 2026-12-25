-- 丁03（D3）：字典类型/选项与系统参数版本
CREATE TABLE platform_dictionary_type (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dictionary_type_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '字典类型；类型编码创建后不可改写';

CREATE TABLE platform_dictionary_item (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    type_id BIGINT UNSIGNED NOT NULL,
    code VARCHAR(64) NOT NULL,
    label VARCHAR(128) NOT NULL,
    storage_value VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/DISABLED',
    sort_order INT NOT NULL DEFAULT 0,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_dictionary_item_code (type_id, code),
    UNIQUE KEY uk_dictionary_item_value (type_id, storage_value),
    KEY idx_dictionary_item_type (type_id, sort_order),
    CONSTRAINT fk_dictionary_item_type FOREIGN KEY (type_id) REFERENCES platform_dictionary_type (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '字典选项；编码与存储值创建后不可改写，停用后保留可辨认旧值';

CREATE TABLE platform_parameter (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    param_key VARCHAR(100) NOT NULL,
    value VARCHAR(512) NOT NULL,
    value_type VARCHAR(16) NOT NULL DEFAULT 'STRING' COMMENT 'STRING/INT/BOOLEAN',
    description VARCHAR(255) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    version INT NOT NULL DEFAULT 1,
    updated_by BIGINT UNSIGNED NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_parameter_key (param_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '系统参数当前版本；_MB 后缀按 1..10240 校验';

CREATE TABLE platform_parameter_history (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    parameter_id BIGINT UNSIGNED NOT NULL,
    version INT NOT NULL,
    value VARCHAR(512) NOT NULL,
    updated_by BIGINT UNSIGNED NULL,
    changed_at DATETIME(3) NOT NULL,
    change_note VARCHAR(255) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_parameter_history_version (parameter_id, version),
    CONSTRAINT fk_parameter_history_parameter FOREIGN KEY (parameter_id) REFERENCES platform_parameter (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '参数历史版本；恢复历史值也生成新版本';

-- 联调样例：资料类型与纸质讲义；单人文件上限参数。
INSERT INTO platform_dictionary_type (id, code, name, status, sort_order, created_at, updated_at)
VALUES (1, 'MATERIAL_TYPE', '资料类型', 'ACTIVE', 1, NOW(3), NOW(3));

INSERT INTO platform_dictionary_item
    (id, type_id, code, label, storage_value, status, sort_order, created_at, updated_at)
VALUES (1, 1, 'PAPER', '纸质讲义', 'PAPER', 'ACTIVE', 1, NOW(3), NOW(3)),
       (2, 1, 'VIDEO', '视频资料', 'VIDEO', 'ACTIVE', 2, NOW(3), NOW(3));

INSERT INTO platform_parameter
    (id, param_key, value, value_type, description, status, version, updated_by, created_at, updated_at)
VALUES (1, 'file_upload_limit_mb', '300', 'INT', '单文件上传上限（MB）', 'ACTIVE', 1, NULL, NOW(3), NOW(3));

INSERT INTO platform_parameter_history
    (id, parameter_id, version, value, updated_by, changed_at, change_note)
VALUES (1, 1, 1, '300', NULL, NOW(3), '初始化');
