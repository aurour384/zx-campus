-- 丙01/丙02/丙03/丙04/丙05：insight 页面菜单入口。id 从 6 起，避开教学域已用的 4、5。
INSERT INTO platform_menu (id, parent_id, code, name, path, sort_order, status)
VALUES (6, NULL, 'insight.batch_stats', '作业批次统计', '/insight/batch-stats', 40, 'ENABLED'),
       (7, NULL, 'insight.teaching_supervision', '教学监督与改进', '/insight/teaching-supervision', 41, 'ENABLED'),
       (8, NULL, 'insight.ai_invocations', 'AI 调用记录', '/insight/ai-invocations', 42, 'ENABLED'),
       (9, NULL, 'insight.ai_skills', '智能体与技能目录', '/insight/ai-skills', 43, 'ENABLED'),
       (10, NULL, 'insight.ai_workflows', 'AI 能力编排', '/insight/ai-workflows', 44, 'ENABLED');

-- 管理员可见全部 insight 页面；教师可见统计与教学监督；学生不可见。
INSERT INTO platform_role_menu (role_id, menu_id)
VALUES (1, 6), (1, 7), (1, 8), (1, 9), (1, 10),
       (2, 6), (2, 7);
