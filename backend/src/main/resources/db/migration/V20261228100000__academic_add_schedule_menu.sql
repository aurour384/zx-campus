-- 排课入口：甲侧「排课与调课」页只有前端路由没有菜单数据，
-- 管理员在「教学安排」下只能看到课程版本与资源下发，排课页无法从导航进入。
-- 用 SELECT 插入，避免固定 menu id 与已合并迁移撞车（#46 教训）。
INSERT INTO platform_menu (parent_id, code, name, path, sort_order, status)
SELECT NULL, 'academic.schedule', '排课与调课', '/academic/schedule', 4, 'ENABLED'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM platform_menu WHERE code = 'academic.schedule');

INSERT INTO platform_role_menu (role_id, menu_id)
SELECT r.id, m.id
FROM platform_role r
JOIN platform_menu m ON m.code = 'academic.schedule'
WHERE r.code = 'ADMIN'
  AND NOT EXISTS (
    SELECT 1 FROM platform_role_menu rm
    WHERE rm.role_id = r.id AND rm.menu_id = m.id
  );
