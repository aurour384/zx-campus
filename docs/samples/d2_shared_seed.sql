-- D2 同库联调样例数据（手写 seed，非 Flyway 迁移）
-- 使用方式：
--   1. 以 dev profile 启动后端一次，让 PlatformSampleDataInitializer 创建 5 个平台账号（2001/2002/3001/3002）；
--   2. 在共用库 zx_campus 执行本文件；
--   3. 文件/录屏二进制不在此 SQL 中，请通过 /api/v1/platform/files、/videos 上传接口生成。
-- 这些数据仅用于联调复验，不进入生产迁移。

SET NAMES utf8mb4;

INSERT IGNORE INTO academic_teacher (id, employee_no, name, account_id, status, created_at, updated_at)
VALUES (2001, 'T2001', '张豪', '2001', 'ACTIVE', NOW(3), NOW(3)),
       (2002, 'T2002', '李文博', '2002', 'ACTIVE', NOW(3), NOW(3));

INSERT IGNORE INTO academic_class (id, class_code, name, head_teacher_id, status, created_at, updated_at)
VALUES (1001, 'C1001', 'A 班', 2001, 'ACTIVE', NOW(3), NOW(3)),
       (1002, 'C1002', 'B 班', 2002, 'ACTIVE', NOW(3), NOW(3));

INSERT IGNORE INTO academic_student (id, student_no, name, account_id, class_id, status, created_at, updated_at)
VALUES (3001, 'S3001', '陈思宁', '3001', 1001, 'ACTIVE', NOW(3), NOW(3)),
       (3002, 'S3002', '周子墨', '3002', 1002, 'ACTIVE', NOW(3), NOW(3));

INSERT IGNORE INTO academic_course_version (id, version_code, name, status, created_at, updated_at)
VALUES (4001, '4001', '课程版本 4001', 'PUBLISHED', NOW(3), NOW(3));

INSERT IGNORE INTO academic_course_outline_item
    (id, course_version_id, parent_id, level, name, standard_hours, sort_order, status, ai_reviewed, created_at, updated_at)
VALUES (5002, 4001, NULL, 'STAGE', '阶段一', 1, 0, 'ACTIVE', 1, NOW(3), NOW(3));

INSERT IGNORE INTO academic_training_plan (id, class_id, course_version_id, name, status, created_at, updated_at)
VALUES (7001, 1002, 4001, 'B 班培养计划', 'ACTIVE', NOW(3), NOW(3)),
       (7002, 1001, 4001, 'A 班培养计划', 'ACTIVE', NOW(3), NOW(3));

-- 供 PR #25 教务 scope（按分工）与平台文件/录屏 scope 复验：teacher2 明确分工到 1002。
INSERT IGNORE INTO academic_teaching_assignment
    (id, training_plan_id, course_version_id, outline_item_id, teacher_id, status, created_at, updated_at)
VALUES (8001, 7001, 4001, 5002, 2002, 'ACTIVE', NOW(3), NOW(3));

INSERT IGNORE INTO academic_session
    (id, training_plan_id, class_id, teacher_id, outline_item_id, classroom, session_date, start_time, end_time, status, created_at, updated_at)
VALUES (5001, 7002, 1001, 2001, 5002, '101', '2026-12-24', '09:00:00', '10:00:00', 'SCHEDULED', NOW(3), NOW(3));
