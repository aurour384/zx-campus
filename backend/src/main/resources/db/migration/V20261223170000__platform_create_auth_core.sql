-- 丁01/丁02（D1）：平台账号、角色、菜单及关联关系；样例账号与菜单仅用于首期联调演示。
CREATE TABLE platform_account (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(64) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    display_name VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_platform_account_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '平台账号';

CREATE TABLE platform_role (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(64) NOT NULL,
    description VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_platform_role_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '平台角色';

CREATE TABLE platform_account_role (
    account_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (account_id, role_id),
    KEY idx_platform_account_role_role (role_id),
    CONSTRAINT fk_platform_account_role_account FOREIGN KEY (account_id) REFERENCES platform_account (id) ON DELETE CASCADE,
    CONSTRAINT fk_platform_account_role_role FOREIGN KEY (role_id) REFERENCES platform_role (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '账号角色关联';

CREATE TABLE platform_menu (
    id BIGINT NOT NULL AUTO_INCREMENT,
    parent_id BIGINT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(64) NOT NULL,
    path VARCHAR(255) NULL,
    icon VARCHAR(64) NULL,
    sort_order INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id),
    UNIQUE KEY uk_platform_menu_code (code),
    KEY idx_platform_menu_parent (parent_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '平台菜单';

CREATE TABLE platform_role_menu (
    role_id BIGINT NOT NULL,
    menu_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, menu_id),
    KEY idx_platform_role_menu_menu (menu_id),
    CONSTRAINT fk_platform_role_menu_role FOREIGN KEY (role_id) REFERENCES platform_role (id) ON DELETE CASCADE,
    CONSTRAINT fk_platform_role_menu_menu FOREIGN KEY (menu_id) REFERENCES platform_menu (id) ON DELETE RESTRICT
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci COMMENT = '角色菜单关联';

-- 首期样例账号：admin / teacher / student，初始密码均为 Zx@12345（BCrypt 编码，登录后应更换）。
INSERT INTO platform_role (id, code, name, description)
VALUES (1, 'ADMIN', '系统管理员', '维护账号、角色、菜单与系统参数'),
       (2, 'TEACHER', '教师', '按分工备课、授课、批改作业'),
       (3, 'STUDENT', '学生', '查看课表、提交作业与作品');

INSERT INTO platform_account (id, username, password_hash, display_name, status)
VALUES (1, 'admin', '$2a$10$JVcPDh6dv2U8xPhbGtpyX.OWkShFFHjigsJ2P67KDh./ZYli4z1Wm', '平台管理员', 'ACTIVE'),
       (2, 'teacher', '$2a$10$JVcPDh6dv2U8xPhbGtpyX.OWkShFFHjigsJ2P67KDh./ZYli4z1Wm', '示例教师', 'ACTIVE'),
       (3, 'student', '$2a$10$JVcPDh6dv2U8xPhbGtpyX.OWkShFFHjigsJ2P67KDh./ZYli4z1Wm', '示例学生', 'ACTIVE');

INSERT INTO platform_account_role (account_id, role_id)
VALUES (1, 1), (2, 2), (3, 3);

INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (1, NULL, 'academic.directory', '师生档案与班级名册', '/academic/directory', 10, 'ENABLED'),
       (2, NULL, 'platform.accounts', '账号管理', '/platform/accounts', 20, 'ENABLED'),
       (3, NULL, 'platform.dictionaries', '字典与参数', '/platform/dictionaries', 30, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 1), (1, 2), (1, 3), (2, 1);
