-- 乙07 / 3.16 · A13/S09：学习与求职辅助业务页面（答疑 / 模拟面试 / 简历辅助）
-- 服务结果由丙07 insight/learning-assistance 提供，本迁移只补乙侧页面入口与菜单授权。
INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (20, NULL, 'teaching.learning_assist', '学习与求职辅助', '/teaching/learning-assistance', 18, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 20), (3, 20);
