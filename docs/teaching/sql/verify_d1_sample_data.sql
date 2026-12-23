-- 知行课堂 D1 验证脚本：教学域样例数据 + 统计口径断言
-- 目标库：MySQL 8.4 空库，先执行 teaching_schema_draft.sql
-- 用法：mysql --default-character-set=utf8mb4 -h 127.0.0.1 -P 3307 -u root zx_campus_d1 -e "source <本文件绝对路径>"
-- 说明：全部为模拟数据，不含真实师生信息。

SET NAMES utf8mb4;

DELETE FROM submission_review;
DELETE FROM assignment_submission_item;
-- 自引用外键 fk_submission_previous 会阻止直接删除旧版本，重置脚本先解链再清空
UPDATE assignment_submission SET previous_submission_id = NULL;
DELETE FROM assignment_submission;
DELETE FROM assignment_batch_item;
DELETE FROM assignment_batch_receiver;
DELETE FROM assignment_batch;

-- ① 同班两批：全班批次 6001 与单人批次 6002（乙02）
INSERT INTO assignment_batch
(id, batch_no, class_id, course_version_id, session_id, teacher_id, title, task_description,
 evaluation_criteria, reference_repo_url, reference_material, independent_note, scope_type,
 receiver_count, status, published_at, due_at, version, created_by, created_at, updated_by, updated_at)
VALUES
(6001, 'AB-20261224-001', 1001, 4001, 5001, 2001, '项目一：需求文档与原型',
 '按课堂讲解完成本次项目的需求文档与原型，说明模块划分与关键流程。',
 '需求完整 40 分、原型可用 40 分、表述清晰 20 分',
 'https://example.com/zx-campus/demo-project', 'MAT-20261223-01',
 '需求文档与原型须本人独立完成。', 'WHOLE_CLASS', 2, 'PUBLISHED',
 '2026-12-24 01:30:00.000', '2026-12-26 15:59:59.000', 0, 2001,
 '2026-12-24 01:30:00.000', 2001, '2026-12-24 01:30:00.000'),
(6002, 'AB-20261224-002', 1001, 4001, 5001, 2001, '补充练习：接口说明',
 '为项目一补充接口说明，单独提交。', '接口完整、字段说明清楚',
 NULL, NULL, '本人独立完成。', 'SINGLE_STUDENT', 1, 'PUBLISHED',
 '2026-12-24 02:10:00.000', '2026-12-27 15:59:59.000', 0, 2001,
 '2026-12-24 02:10:00.000', 2001, '2026-12-24 02:10:00.000');

INSERT INTO assignment_batch_receiver (id, batch_id, student_id, class_id, received_at, revoked_at, revoke_reason) VALUES
(1, 6001, 3001, 1001, '2026-12-24 01:30:00.000', NULL, NULL),
(2, 6001, 3002, 1001, '2026-12-24 01:30:00.000', NULL, NULL),
(3, 6002, 3002, 1001, '2026-12-24 02:10:00.000', NULL, NULL);

INSERT INTO assignment_batch_item (id, batch_id, item_code, item_name, item_type, required_flag, sort_no, remark) VALUES
(6101, 6001, 'REQ_DOC', '需求文档', 'FILE', 1, 1, NULL),
(6102, 6001, 'PROTOTYPE', '原型文件', 'FILE', 1, 2, NULL),
(6103, 6001, 'SUMMARY', '提交说明', 'TEXT', 0, 3, NULL),
(6201, 6002, 'API_DOC', '接口说明', 'FILE', 1, 1, NULL);

-- ② 提交与审核：V1 退回、V2 补交通过，两版并存（乙03、乙04）
INSERT INTO assignment_submission
(id, batch_id, student_id, class_id, version_no, status, submitted_at, first_submission_flag,
 previous_submission_id, summary, repo_url, branch_url, snapshot_saved, snapshot_note, latest_review_id,
 created_at, updated_at)
VALUES
(7001, 6001, 3002, 1001, 1, 'RETURNED', '2026-12-25 12:15:00.000', 1, NULL,
 '需求文档与原型初稿。', 'https://example.com/zx-campus/student-3002',
 'https://example.com/zx-campus/student-3002/tree/feature/req-doc', 0,
 '仅记录分支地址，未留存提交时快照', 8001, '2026-12-25 12:15:00.000', '2026-12-25 13:40:00.000'),
(7002, 6001, 3002, 1001, 2, 'PASSED', '2026-12-26 06:05:00.000', 0, 7001,
 '按退回意见补齐异常流程与接口字段说明。', 'https://example.com/zx-campus/student-3002',
 'https://example.com/zx-campus/student-3002/tree/feature/req-doc-v2', 0,
 '仅记录分支地址，未留存提交时快照', 8002, '2026-12-26 06:05:00.000', '2026-12-26 07:20:00.000');

INSERT INTO assignment_submission_item
(id, submission_id, batch_item_id, item_type, text_content, file_id, external_url, missing_flag, sort_no)
VALUES
(1, 7001, 6101, 'FILE', NULL, '9001', NULL, 0, 1),
(2, 7001, 6102, 'FILE', NULL, '9002', NULL, 0, 2),
(3, 7001, 6103, 'TEXT', '含模块划分与关键流程。', NULL, NULL, 0, 3),
(4, 7002, 6101, 'FILE', NULL, '9003', NULL, 0, 1),
(5, 7002, 6102, 'FILE', NULL, '9004', NULL, 0, 2),
(6, 7002, 6103, 'TEXT', '补充异常流程两页与接口字段说明一页。', NULL, NULL, 0, 3);

INSERT INTO submission_review
(id, submission_id, batch_id, student_id, version_no, reviewer_id, decision, comment, required_fix,
 round_no, reviewed_at, superseded_by_id, superseded_at, created_at)
VALUES
(8001, 7001, 6001, 3002, 1, 2001, 'RETURNED',
 '需求文档缺少异常流程，原型未覆盖登录失败场景。',
 '补充异常流程章节；原型增加登录失败与权限不足两个页面。', 1,
 '2026-12-25 13:40:00.000', NULL, NULL, '2026-12-25 13:40:00.000'),
(8002, 7002, 6001, 3002, 2, 2001, 'PASSED',
 '已补齐退回事宜，异常流程与权限页完整。', NULL, 1,
 '2026-12-26 07:20:00.000', NULL, NULL, '2026-12-26 07:20:00.000');

-- ③ 统计口径样例：20 人接收、16 人交过、2 次补交、12 人通过（丙01 对账用）
INSERT INTO assignment_batch
(id, batch_no, class_id, course_version_id, session_id, teacher_id, title, task_description,
 evaluation_criteria, reference_repo_url, reference_material, independent_note, scope_type,
 receiver_count, status, published_at, due_at, version, created_by, created_at, updated_by, updated_at)
VALUES
(6500, 'AB-20261220-100', 1002, 4001, NULL, 2002, '统计口径样例批次',
 '用于核对提交率与通过率口径的模拟批次。', NULL, NULL, NULL, NULL,
 'PART_SELECTION', 20, 'PUBLISHED',
 '2026-12-20 01:00:00.000', '2026-12-22 15:59:59.000', 0, 2002,
 '2026-12-20 01:00:00.000', 2002, '2026-12-20 01:00:00.000'),
(6600, 'AB-20261220-101', 1002, 4001, NULL, 2002, '零接收样例批次',
 '接收人数为 0，应显示暂无数据。', NULL, NULL, NULL, NULL,
 'PART_SELECTION', 0, 'PUBLISHED',
 '2026-12-20 01:00:00.000', '2026-12-22 15:59:59.000', 0, 2002,
 '2026-12-20 01:00:00.000', 2002, '2026-12-20 01:00:00.000');

INSERT INTO assignment_batch_receiver (batch_id, student_id, class_id, received_at)
SELECT 6500, 3100 + n, 1002, '2026-12-20 01:00:00.000' FROM (
  SELECT 1 AS n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
  UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
  UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
  UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
) AS seq;

INSERT INTO assignment_batch_item (batch_id, item_code, item_name, item_type, required_flag, sort_no)
VALUES (6500, 'DELIVERABLE', '交付成果', 'FILE', 1, 1);

-- 18 行提交：16 名学生各 1 次，其中 3101 与 3113 各多 1 次补交
INSERT INTO assignment_submission
(id, batch_id, student_id, class_id, version_no, status, submitted_at, first_submission_flag,
 previous_submission_id, snapshot_saved, created_at, updated_at)
VALUES
(7101, 6500, 3101, 1002, 1, 'RETURNED', '2026-12-21 02:00:00.000', 1, NULL, 0, '2026-12-21 02:00:00.000', '2026-12-21 07:00:00.000'),
(7102, 6500, 3101, 1002, 2, 'PASSED',   '2026-12-22 01:00:00.000', 0, 7101, 0, '2026-12-22 01:00:00.000', '2026-12-22 02:00:00.000'),
(7103, 6500, 3102, 1002, 1, 'PASSED',   '2026-12-21 02:10:00.000', 1, NULL, 0, '2026-12-21 02:10:00.000', '2026-12-21 07:10:00.000'),
(7104, 6500, 3103, 1002, 1, 'PASSED',   '2026-12-21 02:20:00.000', 1, NULL, 0, '2026-12-21 02:20:00.000', '2026-12-21 07:20:00.000'),
(7105, 6500, 3104, 1002, 1, 'PASSED',   '2026-12-21 02:30:00.000', 1, NULL, 0, '2026-12-21 02:30:00.000', '2026-12-21 07:30:00.000'),
(7106, 6500, 3105, 1002, 1, 'PASSED',   '2026-12-21 02:40:00.000', 1, NULL, 0, '2026-12-21 02:40:00.000', '2026-12-21 07:40:00.000'),
(7107, 6500, 3106, 1002, 1, 'PASSED',   '2026-12-21 02:50:00.000', 1, NULL, 0, '2026-12-21 02:50:00.000', '2026-12-21 07:50:00.000'),
(7108, 6500, 3107, 1002, 1, 'PASSED',   '2026-12-21 03:00:00.000', 1, NULL, 0, '2026-12-21 03:00:00.000', '2026-12-21 08:00:00.000'),
(7109, 6500, 3108, 1002, 1, 'PASSED',   '2026-12-21 03:10:00.000', 1, NULL, 0, '2026-12-21 03:10:00.000', '2026-12-21 08:10:00.000'),
(7110, 6500, 3109, 1002, 1, 'PASSED',   '2026-12-21 03:20:00.000', 1, NULL, 0, '2026-12-21 03:20:00.000', '2026-12-21 08:20:00.000'),
(7111, 6500, 3110, 1002, 1, 'PASSED',   '2026-12-21 03:30:00.000', 1, NULL, 0, '2026-12-21 03:30:00.000', '2026-12-21 08:30:00.000'),
(7112, 6500, 3111, 1002, 1, 'PASSED',   '2026-12-21 03:40:00.000', 1, NULL, 0, '2026-12-21 03:40:00.000', '2026-12-21 09:00:00.000'),
(7113, 6500, 3112, 1002, 1, 'PASSED',   '2026-12-21 03:50:00.000', 1, NULL, 0, '2026-12-21 03:50:00.000', '2026-12-21 08:50:00.000'),
(7114, 6500, 3113, 1002, 1, 'RETURNED', '2026-12-21 04:00:00.000', 1, NULL, 0, '2026-12-21 04:00:00.000', '2026-12-22 01:00:00.000'),
(7115, 6500, 3113, 1002, 2, 'SUBMITTED','2026-12-22 07:00:00.000', 0, 7114, 0, '2026-12-22 07:00:00.000', '2026-12-22 07:00:00.000'),
(7116, 6500, 3114, 1002, 1, 'SUBMITTED','2026-12-21 05:00:00.000', 1, NULL, 0, '2026-12-21 05:00:00.000', '2026-12-21 05:00:00.000'),
(7117, 6500, 3115, 1002, 1, 'SUBMITTED','2026-12-21 05:30:00.000', 1, NULL, 0, '2026-12-21 05:30:00.000', '2026-12-21 05:30:00.000'),
(7118, 6500, 3116, 1002, 1, 'RETURNED', '2026-12-21 06:00:00.000', 1, NULL, 0, '2026-12-21 06:00:00.000', '2026-12-22 01:30:00.000');

INSERT INTO submission_review
(id, submission_id, batch_id, student_id, version_no, reviewer_id, decision, comment, round_no, reviewed_at, created_at)
VALUES
(8101, 7101, 6500, 3101, 1, 2002, 'RETURNED', '缺少测试截图。', 1, '2026-12-21 07:00:00.000', '2026-12-21 07:00:00.000'),
(8102, 7102, 6500, 3101, 2, 2002, 'PASSED',   '已补齐。',       1, '2026-12-22 02:00:00.000', '2026-12-22 02:00:00.000'),
(8103, 7103, 6500, 3102, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 07:10:00.000', '2026-12-21 07:10:00.000'),
(8104, 7104, 6500, 3103, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 07:20:00.000', '2026-12-21 07:20:00.000'),
(8105, 7108, 6500, 3107, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 08:00:00.000', '2026-12-21 08:00:00.000'),
(8106, 7110, 6500, 3109, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 08:20:00.000', '2026-12-21 08:20:00.000'),
(8107, 7111, 6500, 3110, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 08:30:00.000', '2026-12-21 08:30:00.000'),
(8108, 7113, 6500, 3112, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 08:50:00.000', '2026-12-21 08:50:00.000'),
(8109, 7114, 6500, 3113, 1, 2002, 'RETURNED', '接口字段不全。',  1, '2026-12-22 01:00:00.000', '2026-12-22 01:00:00.000'),
(8110, 7118, 6500, 3116, 1, 2002, 'RETURNED', '缺少说明。',      1, '2026-12-22 01:30:00.000', '2026-12-22 01:30:00.000'),
(8111, 7105, 6500, 3104, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 07:30:00.000', '2026-12-21 07:30:00.000'),
(8112, 7106, 6500, 3105, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 07:40:00.000', '2026-12-21 07:40:00.000'),
(8113, 7107, 6500, 3106, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 07:50:00.000', '2026-12-21 07:50:00.000'),
(8114, 7109, 6500, 3108, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 08:10:00.000', '2026-12-21 08:10:00.000'),
(8115, 7112, 6500, 3111, 1, 2002, 'PASSED',   '通过。',         1, '2026-12-21 09:00:00.000', '2026-12-21 09:00:00.000');

-- ④ 统计口径断言（丙01）：应为 20 / 18 / 16 / 12，80%，60%
SELECT
    t.receiverCount,
    t.submissionCount,
    t.submitterCount,
    t.passedStudentCount,
    CONCAT(ROUND(t.submitterCount * 100 / t.receiverCount), '%') AS submitRate,
    CONCAT(ROUND(t.passedStudentCount * 100 / t.receiverCount), '%') AS passRate,
    CASE
        WHEN t.receiverCount = 20 AND t.submissionCount = 18 AND t.submitterCount = 16 AND t.passedStudentCount = 12
        THEN 'PASS' ELSE 'FAIL'
    END AS result
FROM (
    SELECT
        (SELECT COUNT(*) FROM assignment_batch_receiver WHERE batch_id = 6500 AND revoked_at IS NULL) AS receiverCount,
        (SELECT COUNT(*) FROM assignment_submission WHERE batch_id = 6500) AS submissionCount,
        (SELECT COUNT(DISTINCT student_id) FROM assignment_submission WHERE batch_id = 6500) AS submitterCount,
        (SELECT COUNT(*)
           FROM assignment_submission s
           JOIN (SELECT student_id, MAX(version_no) AS maxVersionNo
                   FROM assignment_submission WHERE batch_id = 6500 GROUP BY student_id) m
             ON m.student_id = s.student_id AND m.maxVersionNo = s.version_no
          WHERE s.batch_id = 6500 AND s.status = 'PASSED') AS passedStudentCount
) AS t;

-- ⑤ 零接收批次：应为 0，界面显示暂无数据
SELECT
    b.batch_id,
    b.receiverCount,
    CASE WHEN b.receiverCount = 0 THEN '暂无数据' ELSE '正常' END AS display
FROM (SELECT 6600 AS batch_id,
        (SELECT COUNT(*) FROM assignment_batch_receiver WHERE batch_id = 6600 AND revoked_at IS NULL) AS receiverCount) b;

-- ⑥ 首次批改耗时（分钟，逐生：V1 提交 → 首次结论）
SELECT ROUND(AVG(TIMESTAMPDIFF(MINUTE, f.firstSubmittedAt, r.firstReviewedAt)), 1) AS avgFirstReviewMinutes
FROM (SELECT student_id, MIN(submitted_at) AS firstSubmittedAt
        FROM assignment_submission WHERE batch_id = 6500 AND version_no = 1 GROUP BY student_id) f
JOIN (SELECT student_id, MIN(reviewed_at) AS firstReviewedAt
        FROM submission_review WHERE batch_id = 6500 GROUP BY student_id) r
  ON r.student_id = f.student_id;

-- ⑦ 版本链与历史保留：V1 退回意见仍在，V2 通过
SELECT s.student_id, s.version_no, s.status, s.submitted_at,
       r.decision, r.comment, r.reviewed_at, s.snapshot_saved
FROM assignment_submission s
LEFT JOIN submission_review r ON r.submission_id = s.id AND r.superseded_by_id IS NULL
WHERE s.batch_id = 6001 AND s.student_id = 3002
ORDER BY s.version_no;

-- ⑧ 作业通过不改变课程已学：本域无课程进度字段，断言不存在自动写入路径
SELECT COUNT(*) AS courseProgressRowsInTeachingDomain
FROM information_schema.tables
WHERE table_schema = DATABASE() AND table_name IN ('course_student_progress', 'session_student_status');
