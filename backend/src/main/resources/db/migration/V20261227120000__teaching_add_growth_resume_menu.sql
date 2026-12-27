-- 乙05：成长履历聚合页面入口（学生本人、教师按班级范围、管理员全量只读）。
INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (21, NULL, 'teaching.growth_resume', '成长履历', '/teaching/growth-resume', 19, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 21), (2, 21), (3, 21);
