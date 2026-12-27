-- 课程版本入口：甲03 课程版本与修订对比页当前只有路由没有菜单，
-- 管理员在「教学安排」下看不到入口，D6 演示无法进入对比页。
-- 用 SELECT 插入，避免固定 menu id 与已合并迁移撞车（#46 教训）。
INSERT INTO platform_menu (parent_id, code, name, path, sort_order, status)
SELECT NULL, 'academic.courses', '课程版本', '/academic/courses', 5, 'ENABLED'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM platform_menu WHERE code = 'academic.courses');

INSERT INTO platform_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM platform_role r
JOIN platform_menu m ON m.code = 'academic.courses'
WHERE r.code = 'ADMIN'
  AND NOT EXISTS (
    SELECT 1 FROM platform_role_menu rm
    WHERE rm.role_id = r.id AND rm.menu_id = m.id
  );
