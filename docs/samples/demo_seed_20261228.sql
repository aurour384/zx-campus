-- 知行课堂 · A 组演示样例数据（D6/D7 演示，2026-12-28）
-- 来源：zx_campus_d6_demo 业务表（mysqldump --no-create-info，INSERT IGNORE）
-- 使用方式：
--   1. 以 dev profile 启动后端一次，让 PlatformSampleDataInitializer 创建平台账号（2001/2002/3001/3002 及 admin/teacher/student）；
--   2. 在目标库执行本文件；INSERT IGNORE 可重复执行，不会造成主键冲突；
--   3. 平台菜单/字典/角色权限由 Flyway 迁移提供，本文件不含 platform_* 与审计日志、文件/录屏二进制。
-- 说明：仅用于联调与演示复现，不进入生产迁移。

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

INSERT  IGNORE INTO `academic_class` (`id`, `class_code`, `name`, `head_teacher_id`, `course_version_id`, `status`, `created_at`, `updated_at`) VALUES (1001,'C1001','A 班',2001,4001,'ACTIVE','2026-12-27 15:08:51.977','2026-12-27 15:08:51.977');
INSERT  IGNORE INTO `academic_class` (`id`, `class_code`, `name`, `head_teacher_id`, `course_version_id`, `status`, `created_at`, `updated_at`) VALUES (1002,'C1002','B 班',2002,NULL,'ACTIVE','2026-12-27 15:08:51.977','2026-12-27 15:08:51.977');

INSERT  IGNORE INTO `academic_course_outline_item` (`id`, `course_version_id`, `parent_id`, `level`, `name`, `core_technology`, `standard_hours`, `sort_order`, `status`, `ai_reviewed`, `created_at`, `updated_at`) VALUES (5002,4001,NULL,'STAGE','阶段一',NULL,1,0,'ACTIVE',1,'2026-12-27 15:08:51.983','2026-12-27 15:08:51.983');
INSERT  IGNORE INTO `academic_course_outline_item` (`id`, `course_version_id`, `parent_id`, `level`, `name`, `core_technology`, `standard_hours`, `sort_order`, `status`, `ai_reviewed`, `created_at`, `updated_at`) VALUES (5008,4003,NULL,'STAGE','D6 阶段',NULL,1,0,'ACTIVE',1,'2026-12-27 15:08:52.077','2026-12-27 15:08:52.077');
INSERT  IGNORE INTO `academic_course_outline_item` (`id`, `course_version_id`, `parent_id`, `level`, `name`, `core_technology`, `standard_hours`, `sort_order`, `status`, `ai_reviewed`, `created_at`, `updated_at`) VALUES (5009,4003,5008,'LESSON','D6 课程',NULL,1,0,'ACTIVE',1,'2026-12-27 15:08:52.077','2026-12-27 15:08:52.077');

INSERT  IGNORE INTO `academic_course_version` (`id`, `version_code`, `name`, `status`, `published_at`, `created_at`, `updated_at`) VALUES (4001,'4001','课程版本 4001','PUBLISHED',NULL,'2026-12-27 15:08:51.981','2026-12-27 15:08:51.981');
INSERT  IGNORE INTO `academic_course_version` (`id`, `version_code`, `name`, `status`, `published_at`, `created_at`, `updated_at`) VALUES (4003,'4003','D6 演示版本','PUBLISHED',NULL,'2026-12-27 15:08:52.076','2026-12-27 15:08:52.076');


INSERT  IGNORE INTO `academic_lesson_prep` (`id`, `prep_no`, `class_id`, `teacher_id`, `title`, `required_types`, `status`, `submitted_at`, `submitted_snapshot`, `confirmed_at`, `confirmed_snapshot`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (1,'BP-20261227-001',1001,2001,'第一次备课','LESSON_PLAN,SLIDE','DRAFT',NULL,NULL,NULL,NULL,0,2001,'2026-12-27 07:37:06.778',NULL,'2026-12-27 07:37:06.778');





INSERT  IGNORE INTO `academic_session` (`id`, `training_plan_id`, `class_id`, `teacher_id`, `outline_item_id`, `classroom`, `session_date`, `start_time`, `end_time`, `status`, `created_at`, `updated_at`) VALUES (5001,7002,1001,2001,5002,'101','2026-12-24','09:00:00','10:00:00','SCHEDULED','2026-12-27 15:08:51.987','2026-12-27 15:08:51.987');
INSERT  IGNORE INTO `academic_session` (`id`, `training_plan_id`, `class_id`, `teacher_id`, `outline_item_id`, `classroom`, `session_date`, `start_time`, `end_time`, `status`, `created_at`, `updated_at`) VALUES (5002,7003,1001,2001,5009,'A101','2026-12-29','09:00:00','10:00:00','SCHEDULED','2026-12-27 07:12:02.688','2026-12-27 07:12:02.688');
INSERT  IGNORE INTO `academic_session` (`id`, `training_plan_id`, `class_id`, `teacher_id`, `outline_item_id`, `classroom`, `session_date`, `start_time`, `end_time`, `status`, `created_at`, `updated_at`) VALUES (5003,7003,1001,2001,5009,'A102','2026-12-30','09:00:00','10:00:00','SCHEDULED','2026-12-27 07:12:02.772','2026-12-27 07:12:07.127');

INSERT  IGNORE INTO `academic_session_reschedule` (`id`, `session_id`, `class_id`, `old_session_date`, `old_start_time`, `old_end_time`, `old_classroom`, `new_session_date`, `new_start_time`, `new_end_time`, `new_classroom`, `reason`, `operator`, `created_at`) VALUES (1,5003,1001,'2026-12-29','10:00:00','11:00:00','A101','2026-12-30','09:00:00','10:00:00','A102','teacher conflict','admin','2026-12-27 07:12:07.123');

INSERT  IGNORE INTO `academic_student` (`id`, `student_no`, `name`, `major`, `phone`, `email`, `account_id`, `class_id`, `status`, `created_at`, `updated_at`) VALUES (3001,'S3001','陈思宁',NULL,NULL,NULL,'3001',1001,'ACTIVE','2026-12-27 15:08:51.979','2026-12-27 15:08:51.979');
INSERT  IGNORE INTO `academic_student` (`id`, `student_no`, `name`, `major`, `phone`, `email`, `account_id`, `class_id`, `status`, `created_at`, `updated_at`) VALUES (3002,'S3002','周子墨',NULL,NULL,NULL,'3002',1002,'ACTIVE','2026-12-27 15:08:51.979','2026-12-27 15:08:51.979');

INSERT  IGNORE INTO `academic_teacher` (`id`, `employee_no`, `name`, `account_id`, `teaching_direction`, `qualification`, `phone`, `email`, `status`, `created_at`, `updated_at`) VALUES (2001,'T2001','张豪','2001',NULL,NULL,NULL,NULL,'ACTIVE','2026-12-27 15:08:51.974','2026-12-27 15:08:51.974');
INSERT  IGNORE INTO `academic_teacher` (`id`, `employee_no`, `name`, `account_id`, `teaching_direction`, `qualification`, `phone`, `email`, `status`, `created_at`, `updated_at`) VALUES (2002,'T2002','李文博','2002',NULL,NULL,NULL,NULL,'ACTIVE','2026-12-27 15:08:51.974','2026-12-27 15:08:51.974');

INSERT  IGNORE INTO `academic_teaching_assignment` (`id`, `training_plan_id`, `course_version_id`, `outline_item_id`, `teacher_id`, `status`, `created_at`, `updated_at`) VALUES (8001,7001,4001,5002,2002,'ACTIVE','2026-12-27 15:08:51.985','2026-12-27 15:08:51.985');
INSERT  IGNORE INTO `academic_teaching_assignment` (`id`, `training_plan_id`, `course_version_id`, `outline_item_id`, `teacher_id`, `status`, `created_at`, `updated_at`) VALUES (8002,7003,4003,5009,2001,'ACTIVE','2026-12-27 15:12:02.494','2026-12-27 15:12:02.494');

INSERT  IGNORE INTO `academic_training_plan` (`id`, `class_id`, `course_version_id`, `name`, `status`, `created_at`, `updated_at`) VALUES (7001,1002,4001,'B 班培养计划','ACTIVE','2026-12-27 15:08:51.984','2026-12-27 15:08:51.984');
INSERT  IGNORE INTO `academic_training_plan` (`id`, `class_id`, `course_version_id`, `name`, `status`, `created_at`, `updated_at`) VALUES (7002,1001,4001,'A 班培养计划','ARCHIVED','2026-12-27 15:08:51.984','2026-12-27 15:08:51.984');
INSERT  IGNORE INTO `academic_training_plan` (`id`, `class_id`, `course_version_id`, `name`, `status`, `created_at`, `updated_at`) VALUES (7003,1001,4003,'A 班 D6 培养计划','ACTIVE','2026-12-27 15:08:52.080','2026-12-27 15:08:52.080');

INSERT  IGNORE INTO `assignment_batch` (`id`, `batch_no`, `class_id`, `course_version_id`, `session_id`, `teacher_id`, `title`, `task_description`, `evaluation_criteria`, `reference_repo_url`, `reference_material`, `independent_note`, `scope_type`, `receiver_count`, `status`, `published_at`, `due_at`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (3,'AB-20261227-001',1001,4003,NULL,2001,'D6 regression batch','duplicate and version',NULL,NULL,NULL,NULL,'SINGLE_STUDENT',1,'PUBLISHED','2026-12-27 07:10:57.717','2027-01-10 15:59:00.000',1,2001,'2026-12-27 07:10:56.713',2001,'2026-12-27 07:10:57.717');
INSERT  IGNORE INTO `assignment_batch` (`id`, `batch_no`, `class_id`, `course_version_id`, `session_id`, `teacher_id`, `title`, `task_description`, `evaluation_criteria`, `reference_repo_url`, `reference_material`, `independent_note`, `scope_type`, `receiver_count`, `status`, `published_at`, `due_at`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (4,'AB-20261227-002',1001,4003,NULL,2001,'D6 second batch','mismatch and missing',NULL,NULL,NULL,NULL,'SINGLE_STUDENT',1,'PUBLISHED','2026-12-27 07:11:01.860','2027-01-10 15:59:00.000',1,2001,'2026-12-27 07:11:01.126',2001,'2026-12-27 07:11:01.860');
INSERT  IGNORE INTO `assignment_batch` (`id`, `batch_no`, `class_id`, `course_version_id`, `session_id`, `teacher_id`, `title`, `task_description`, `evaluation_criteria`, `reference_repo_url`, `reference_material`, `independent_note`, `scope_type`, `receiver_count`, `status`, `published_at`, `due_at`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (5,'AB-20261227-003',1001,4003,NULL,2001,'D7 live demo','record, return, resubmit and works',NULL,NULL,NULL,NULL,'SINGLE_STUDENT',1,'PUBLISHED','2026-12-27 07:12:27.533','2027-01-10 15:59:00.000',1,2001,'2026-12-27 07:12:24.012',2001,'2026-12-27 07:12:27.533');
INSERT  IGNORE INTO `assignment_batch` (`id`, `batch_no`, `class_id`, `course_version_id`, `session_id`, `teacher_id`, `title`, `task_description`, `evaluation_criteria`, `reference_repo_url`, `reference_material`, `independent_note`, `scope_type`, `receiver_count`, `status`, `published_at`, `due_at`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (6,'AB-20261227-004',1001,4003,NULL,2001,'y','t',NULL,'y',NULL,'y','WHOLE_CLASS',1,'PUBLISHED','2026-12-27 08:11:07.726','2026-12-29 16:00:00.000',1,2001,'2026-12-27 08:11:07.693',2001,'2026-12-27 08:11:07.726');
INSERT  IGNORE INTO `assignment_batch` (`id`, `batch_no`, `class_id`, `course_version_id`, `session_id`, `teacher_id`, `title`, `task_description`, `evaluation_criteria`, `reference_repo_url`, `reference_material`, `independent_note`, `scope_type`, `receiver_count`, `status`, `published_at`, `due_at`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (7,'AB-20261227-005',1001,4003,NULL,2001,'Refresh check','teacher refresh regression',NULL,NULL,NULL,NULL,'SINGLE_STUDENT',1,'PUBLISHED','2026-12-27 08:21:05.846','2026-12-29 01:17:00.000',3,2001,'2026-12-27 08:21:05.592',2001,'2026-12-28 01:17:58.843');
INSERT  IGNORE INTO `assignment_batch` (`id`, `batch_no`, `class_id`, `course_version_id`, `session_id`, `teacher_id`, `title`, `task_description`, `evaluation_criteria`, `reference_repo_url`, `reference_material`, `independent_note`, `scope_type`, `receiver_count`, `status`, `published_at`, `due_at`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (8,'AB-20261227-006',1001,4003,NULL,2001,'2','555',NULL,'https://www.educoder.net/tasks/EXQMOY4O/4191207/lov87wxqj9na?coursesId=EXQMOY4O',NULL,'https://www.educoder.net/tasks/EXQMOY4O/4191207/lov87wxqj9na?coursesId=EXQMOY4O','WHOLE_CLASS',1,'PUBLISHED','2026-12-27 09:12:17.553','2026-11-29 13:11:00.000',1,2001,'2026-12-27 09:12:17.530',2001,'2026-12-27 09:12:17.553');

INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (4,3,'REQ_DOC','Requirement doc','TEXT',1,0,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (5,3,'BRANCH','Personal branch','BRANCH_URL',1,1,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (6,4,'B2_DOC','Second doc','TEXT',1,0,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (7,5,'REQ_DOC','Requirement doc','TEXT',1,0,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (8,5,'BRANCH','Personal branch','BRANCH_URL',1,1,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (9,6,'REQ_DOC','需求文档','TEXT',1,0,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (10,6,'BRANCH','个人分支地址','BRANCH_URL',1,1,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (11,7,'REQ_DOC','Requirement doc','TEXT',1,0,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (12,8,'REQ_DOC','需求文档','TEXT',1,0,NULL);
INSERT  IGNORE INTO `assignment_batch_item` (`id`, `batch_id`, `item_code`, `item_name`, `item_type`, `required_flag`, `sort_no`, `remark`) VALUES (13,8,'BRANCH','个人分支地址','BRANCH_URL',1,1,NULL);

INSERT  IGNORE INTO `assignment_batch_receiver` (`id`, `batch_id`, `student_id`, `class_id`, `received_at`, `revoked_at`, `revoke_reason`) VALUES (3,3,3001,1001,'2026-12-27 07:10:56.713',NULL,NULL);
INSERT  IGNORE INTO `assignment_batch_receiver` (`id`, `batch_id`, `student_id`, `class_id`, `received_at`, `revoked_at`, `revoke_reason`) VALUES (4,4,3001,1001,'2026-12-27 07:11:01.126',NULL,NULL);
INSERT  IGNORE INTO `assignment_batch_receiver` (`id`, `batch_id`, `student_id`, `class_id`, `received_at`, `revoked_at`, `revoke_reason`) VALUES (5,5,3001,1001,'2026-12-27 07:12:24.012',NULL,NULL);
INSERT  IGNORE INTO `assignment_batch_receiver` (`id`, `batch_id`, `student_id`, `class_id`, `received_at`, `revoked_at`, `revoke_reason`) VALUES (6,6,3001,1001,'2026-12-27 08:11:07.693',NULL,NULL);
INSERT  IGNORE INTO `assignment_batch_receiver` (`id`, `batch_id`, `student_id`, `class_id`, `received_at`, `revoked_at`, `revoke_reason`) VALUES (7,7,3001,1001,'2026-12-27 08:21:05.592',NULL,NULL);
INSERT  IGNORE INTO `assignment_batch_receiver` (`id`, `batch_id`, `student_id`, `class_id`, `received_at`, `revoked_at`, `revoke_reason`) VALUES (8,8,3001,1001,'2026-12-27 09:12:17.530',NULL,NULL);

INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (3,3,3001,1001,1,'RETURNED','2026-12-27 07:10:59.598',1,NULL,'V1',NULL,NULL,0,'未提交分支地址',2,'2026-12-27 07:10:59.598','2026-12-27 07:11:06.320');
INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (4,4,3001,1001,1,'SUBMITTED','2026-12-27 07:11:04.972',1,NULL,NULL,NULL,NULL,0,'未提交分支地址',NULL,'2026-12-27 07:11:04.972','2026-12-27 07:11:04.972');
INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (5,3,3001,1001,2,'PASSED','2026-12-27 07:11:06.920',0,3,'V2',NULL,NULL,0,'未提交分支地址',3,'2026-12-27 07:11:06.920','2026-12-27 07:11:08.275');
INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (6,5,3001,1001,1,'RETURNED','2026-12-27 07:13:11.668',1,NULL,NULL,NULL,NULL,0,'未提交分支地址',4,'2026-12-27 07:13:11.668','2026-12-27 07:14:06.132');
INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (7,5,3001,1001,2,'PASSED','2026-12-27 07:14:50.040',0,6,NULL,NULL,NULL,0,'未提交分支地址',5,'2026-12-27 07:14:50.040','2026-12-27 07:15:03.827');
INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (8,6,3001,1001,1,'RETURNED','2026-12-27 08:12:21.717',1,NULL,'y','https://www.educoder.net/classrooms/EXQMOY4O/shixun_homework/4191207/detail?tabs=1','https://www.educoder.net/classrooms/EXQMOY4O/shixun_homework/4191207/detail?tabs=1',0,'仅记录分支地址，未留存当时的代码快照',6,'2026-12-27 08:12:21.717','2026-12-28 01:20:10.064');
INSERT  IGNORE INTO `assignment_submission` (`id`, `batch_id`, `student_id`, `class_id`, `version_no`, `status`, `submitted_at`, `first_submission_flag`, `previous_submission_id`, `summary`, `repo_url`, `branch_url`, `snapshot_saved`, `snapshot_note`, `latest_review_id`, `created_at`, `updated_at`) VALUES (9,7,3001,1001,1,'SUBMITTED','2026-12-27 08:21:47.413',1,NULL,'refresh check submission',NULL,NULL,0,'未提交分支地址',NULL,'2026-12-27 08:21:47.413','2026-12-27 08:21:47.413');

INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (4,3,4,'TEXT','doc v1',NULL,NULL,0,0);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (5,3,5,'BRANCH_URL',NULL,NULL,'https://github.com/aurour384/zx-campus/tree/feat/student-3001',0,1);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (6,4,6,'TEXT','second doc',NULL,NULL,0,0);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (7,5,4,'TEXT','doc v2',NULL,NULL,0,0);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (8,5,5,'BRANCH_URL',NULL,NULL,'https://github.com/aurour384/zx-campus/tree/feat/student-3001-v2',0,1);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (9,6,7,'TEXT','This is a sample requirement description for D7 live demo submission.',NULL,NULL,0,0);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (10,6,8,'BRANCH_URL',NULL,NULL,'https://github.com/aurour384/zx-campus/tree/feat/student-3001',0,1);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (11,7,7,'TEXT','This is the requirement document for D7 live demo V2. It describes the branch purpose and changes as requested.',NULL,NULL,0,0);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (12,7,8,'BRANCH_URL',NULL,NULL,'https://github.com/student-3001/d7-demo/tree/feat/branch-v2',0,1);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (13,8,9,'TEXT','y',NULL,NULL,0,0);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (14,8,10,'BRANCH_URL',NULL,NULL,'https://www.educoder.net/classrooms/EXQMOY4O/shixun_homework/4191207/detail?tabs=1',0,1);
INSERT  IGNORE INTO `assignment_submission_item` (`id`, `submission_id`, `batch_item_id`, `item_type`, `text_content`, `file_id`, `external_url`, `missing_flag`, `sort_no`) VALUES (15,9,11,'TEXT','submitted after teacher opened page',NULL,NULL,0,0);








INSERT  IGNORE INTO `insight_learning_assist_record` (`id`, `student_id`, `viewer_id`, `service_type`, `position_ref`, `job_requirement`, `selected_materials`, `input_text`, `result_text`, `evidence_basis`, `evidence_gaps`, `simulated`, `created_at`) VALUES (1,'3001','3001','JOB_MATCH','1','熟练掌握Java相关的知识','D7 live demo · V2,课程已学：D6 演示版本',NULL,'模拟结果：能力 JOB_MATCH@v1.0 已处理 LEARNING_ASSIST/3001:JOB_MATCH（资料版本 materials:D7 live demo · V2,课程已学：D6 演示版本）。未接入真实服务，结果仅供演示。','仅使用本次选定材料：D7 live demo · V2、课程已学：D6 演示版本；岗位：Java后端实习生（来源：校园招聘平台）','（模拟）与岗位要求相关但未在所选材料中找到佐证的经历不会写成事实；不引用同学作品或整班录屏。',1,'2026-12-28 09:31:02.544');
INSERT  IGNORE INTO `insight_learning_assist_record` (`id`, `student_id`, `viewer_id`, `service_type`, `position_ref`, `job_requirement`, `selected_materials`, `input_text`, `result_text`, `evidence_basis`, `evidence_gaps`, `simulated`, `created_at`) VALUES (2,'3001','3001','JOB_MATCH','1','熟练掌握Java相关的知识','D7 live demo · V2,课程已学：D6 演示版本',NULL,'模拟结果：能力 JOB_MATCH@v1.0 已处理 LEARNING_ASSIST/3001:JOB_MATCH（资料版本 materials:D7 live demo · V2,课程已学：D6 演示版本）。未接入真实服务，结果仅供演示。','仅使用本次选定材料：D7 live demo · V2、课程已学：D6 演示版本；岗位：Java后端实习生（来源：校园招聘平台）','（模拟）与岗位要求相关但未在所选材料中找到佐证的经历不会写成事实；不引用同学作品或整班录屏。',1,'2026-12-28 09:31:04.634');
INSERT  IGNORE INTO `insight_learning_assist_record` (`id`, `student_id`, `viewer_id`, `service_type`, `position_ref`, `job_requirement`, `selected_materials`, `input_text`, `result_text`, `evidence_basis`, `evidence_gaps`, `simulated`, `created_at`) VALUES (3,'3001','3001','JOB_MATCH','1','熟练掌握Java相关的知识','D7 live demo · V2,课程已学：D6 演示版本',NULL,'模拟结果：能力 JOB_MATCH@v1.0 已处理 LEARNING_ASSIST/3001:JOB_MATCH（资料版本 materials:D7 live demo · V2,课程已学：D6 演示版本）。未接入真实服务，结果仅供演示。','仅使用本次选定材料：D7 live demo · V2、课程已学：D6 演示版本；岗位：Java后端实习生（来源：校园招聘平台）','（模拟）与岗位要求相关但未在所选材料中找到佐证的经历不会写成事实；不引用同学作品或整班录屏。',1,'2026-12-28 09:31:10.989');
INSERT  IGNORE INTO `insight_learning_assist_record` (`id`, `student_id`, `viewer_id`, `service_type`, `position_ref`, `job_requirement`, `selected_materials`, `input_text`, `result_text`, `evidence_basis`, `evidence_gaps`, `simulated`, `created_at`) VALUES (4,'3001','3001','JOB_MATCH','1','java','D7 live demo · V2,课程已学：D6 演示版本',NULL,'模拟结果：能力 JOB_MATCH@v1.0 已处理 LEARNING_ASSIST/3001:JOB_MATCH（资料版本 materials:D7 live demo · V2,课程已学：D6 演示版本）。未接入真实服务，结果仅供演示。','仅使用本次选定材料：D7 live demo · V2、课程已学：D6 演示版本；岗位：Java后端实习生（来源：校园招聘平台）','（模拟）与岗位要求相关但未在所选材料中找到佐证的经历不会写成事实；不引用同学作品或整班录屏。',1,'2026-12-28 09:31:34.490');





INSERT  IGNORE INTO `submission_review` (`id`, `submission_id`, `batch_id`, `student_id`, `version_no`, `reviewer_id`, `decision`, `comment`, `required_fix`, `round_no`, `reviewed_at`, `superseded_by_id`, `superseded_at`, `created_at`) VALUES (2,3,3,3001,1,2001,'RETURNED','branch missing note','add branch note',1,'2026-12-27 07:11:06.320',NULL,NULL,'2026-12-27 07:11:06.320');
INSERT  IGNORE INTO `submission_review` (`id`, `submission_id`, `batch_id`, `student_id`, `version_no`, `reviewer_id`, `decision`, `comment`, `required_fix`, `round_no`, `reviewed_at`, `superseded_by_id`, `superseded_at`, `created_at`) VALUES (3,5,3,3001,2,2001,'PASSED','V2 accepted',NULL,1,'2026-12-27 07:11:08.275',NULL,NULL,'2026-12-27 07:11:08.275');
INSERT  IGNORE INTO `submission_review` (`id`, `submission_id`, `batch_id`, `student_id`, `version_no`, `reviewer_id`, `decision`, `comment`, `required_fix`, `round_no`, `reviewed_at`, `superseded_by_id`, `superseded_at`, `created_at`) VALUES (4,6,5,3001,1,2001,'RETURNED','branch note missing, please add a note describing the branch purpose and changes.','add branch note describing the branch purpose and changes',1,'2026-12-27 07:14:06.132',NULL,NULL,'2026-12-27 07:14:06.132');
INSERT  IGNORE INTO `submission_review` (`id`, `submission_id`, `batch_id`, `student_id`, `version_no`, `reviewer_id`, `decision`, `comment`, `required_fix`, `round_no`, `reviewed_at`, `superseded_by_id`, `superseded_at`, `created_at`) VALUES (5,7,5,3001,2,2001,'PASSED','V2 accepted, branch note added',NULL,1,'2026-12-27 07:15:03.827',NULL,NULL,'2026-12-27 07:15:03.827');
INSERT  IGNORE INTO `submission_review` (`id`, `submission_id`, `batch_id`, `student_id`, `version_no`, `reviewer_id`, `decision`, `comment`, `required_fix`, `round_no`, `reviewed_at`, `superseded_by_id`, `superseded_at`, `created_at`) VALUES (6,8,6,3001,1,2001,'RETURNED','重写','解答过程',1,'2026-12-28 01:20:10.064',NULL,NULL,'2026-12-28 01:20:10.064');

INSERT  IGNORE INTO `teaching_change_log` (`id`, `object_type`, `object_id`, `field_code`, `before_value`, `after_value`, `reason`, `operator_id`, `operated_at`) VALUES (1,'ASSIGNMENT_BATCH',7,'due_at','2027-01-10T23:59:00+08:00','2026-12-29T09:17:00+08:00','9',2001,'2026-12-28 01:17:55.251');

INSERT  IGNORE INTO `teaching_class_question` (`id`, `class_id`, `course_version_id`, `session_id`, `knowledge_point`, `student_id`, `content`, `status`, `created_at`, `updated_at`) VALUES (1,1001,4001,5001,'线性代数',3001,'未懂','OPEN','2026-12-28 01:11:35.277','2026-12-28 01:11:35.277');

INSERT  IGNORE INTO `teaching_course_student_progress` (`id`, `class_id`, `course_version_id`, `student_id`, `learned_flag`, `learned_at`, `confirmed_by`, `source_record_id`, `updated_at`) VALUES (3,1001,4003,3001,1,'2026-12-27 07:15:04.249',2001,NULL,'2026-12-27 07:15:04.249');

INSERT  IGNORE INTO `teaching_job_material` (`id`, `student_id`, `material_type`, `ref_id`, `label`, `removed_at`, `created_at`, `updated_at`) VALUES (1,3001,'COURSE_PROGRESS','4003','课程已学：D6 演示版本',NULL,'2026-12-27 12:01:17.330','2026-12-28 01:11:48.662');
INSERT  IGNORE INTO `teaching_job_material` (`id`, `student_id`, `material_type`, `ref_id`, `label`, `removed_at`, `created_at`, `updated_at`) VALUES (2,3001,'SUBMISSION','7','D7 live demo · V2',NULL,'2026-12-28 01:11:53.405','2026-12-28 01:11:53.405');

INSERT  IGNORE INTO `teaching_job_position` (`id`, `title`, `source`, `duties`, `skill_requirements`, `status`, `created_by`, `created_at`, `updated_at`) VALUES (1,'Java后端实习生','校园招聘平台','Java后端','熟练掌握Java相关的知识','ENABLED',1,'2026-12-28 01:29:34.332','2026-12-28 01:29:34.332');


INSERT  IGNORE INTO `teaching_session_record` (`id`, `session_id`, `class_id`, `course_version_id`, `teacher_id`, `planned_start_at`, `planned_end_at`, `planned_content`, `actual_start_at`, `actual_end_at`, `actual_content`, `progress_note`, `status`, `version`, `created_by`, `created_at`, `updated_by`, `updated_at`) VALUES (2,5001,1001,4003,2001,NULL,NULL,NULL,'2026-12-28 01:00:00.000','2026-12-28 03:00:00.000','D6 regression',NULL,'RECORDED',0,2001,'2026-12-27 07:10:58.353',NULL,'2026-12-27 07:10:58.353');

INSERT  IGNORE INTO `teaching_session_student_status` (`id`, `record_id`, `session_id`, `class_id`, `student_id`, `completed_flag`, `completed_by`, `completed_at`, `updated_at`) VALUES (1,2,5001,1001,3001,1,2001,'2026-12-27 08:07:10.821','2026-12-27 08:07:10.821');
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

