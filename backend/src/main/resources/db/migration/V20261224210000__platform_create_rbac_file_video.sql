-- 丁02/丁05/丁06（D2）：文件、业务引用、课堂录屏；角色与班级范围继续使用现有 platform_role / platform_account_role。
CREATE TABLE platform_file_object (
    id BIGINT NOT NULL AUTO_INCREMENT,
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(160) NOT NULL,
    size_bytes BIGINT UNSIGNED NOT NULL,
    purpose VARCHAR(32) NOT NULL,
    version_no INT UNSIGNED NOT NULL DEFAULT 1,
    storage_key VARCHAR(64) NOT NULL,
    class_id BIGINT UNSIGNED NULL COMMENT '可选：文件所属班级作用域',
    uploaded_by BIGINT NOT NULL,
    uploaded_at DATETIME(3) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'AVAILABLE',
    PRIMARY KEY (id),
    UNIQUE KEY uk_platform_file_storage (storage_key),
    KEY idx_platform_file_uploader (uploaded_by, uploaded_at),
    KEY idx_platform_file_class (class_id),
    CONSTRAINT fk_platform_file_uploader FOREIGN KEY (uploaded_by) REFERENCES platform_account (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '平台文件对象：实际内容存私有目录，库内保存元信息';

CREATE TABLE platform_file_reference (
    id BIGINT NOT NULL AUTO_INCREMENT,
    file_id BIGINT NOT NULL,
    version_no INT UNSIGNED NOT NULL,
    module VARCHAR(16) NOT NULL,
    business_type VARCHAR(32) NOT NULL,
    business_id VARCHAR(64) NOT NULL,
    bound_by BIGINT NOT NULL,
    bound_at DATETIME(3) NOT NULL,
    revoked_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    KEY idx_platform_file_ref_file (file_id),
    KEY idx_platform_file_ref_business (module, business_type, business_id),
    CONSTRAINT fk_platform_file_ref_file FOREIGN KEY (file_id) REFERENCES platform_file_object (id) ON DELETE RESTRICT,
    CONSTRAINT fk_platform_file_ref_bound_by FOREIGN KEY (bound_by) REFERENCES platform_account (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '业务对象对平台文件的引用；有引用时不可直接清理';

CREATE TABLE platform_video (
    id BIGINT NOT NULL AUTO_INCREMENT,
    file_id BIGINT NOT NULL,
    session_id BIGINT UNSIGNED NOT NULL COMMENT '教学场次编号（甲04/乙01）',
    class_id BIGINT UNSIGNED NOT NULL COMMENT '班级编号（甲02）',
    uploaded_by BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'UPLOADED',
    transcript_status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    evaluation_status VARCHAR(16) NOT NULL DEFAULT 'NONE',
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_platform_video_session (session_id),
    KEY idx_platform_video_class (class_id),
    CONSTRAINT fk_platform_video_file FOREIGN KEY (file_id) REFERENCES platform_file_object (id) ON DELETE RESTRICT,
    CONSTRAINT fk_platform_video_uploaded_by FOREIGN KEY (uploaded_by) REFERENCES platform_account (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '课堂录屏：绑定班级与场次，视频/转写/评价状态分开保存';

INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (11, NULL, 'platform.files', '文件管理', '/platform/files', 50, 'ENABLED'),
       (12, NULL, 'platform.videos', '课堂录屏', '/platform/videos', 51, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 11), (1, 12), (2, 11), (2, 12), (3, 12);
