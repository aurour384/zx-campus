-- 乙01/乙02/乙03：教师授课与作业、学生课程与作业菜单。
INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (4, NULL, 'teaching.teacher', '授课与作业', '/teaching/teacher', 15, 'ENABLED'),
       (5, NULL, 'teaching.student', '我的课程与作业', '/teaching/student', 15, 'ENABLED');

INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 4), (1, 5), (2, 4), (3, 5);
