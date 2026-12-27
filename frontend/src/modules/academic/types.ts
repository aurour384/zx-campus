export interface TeacherView {
  teacherId: string;
  employeeNo: string;
  name: string;
  accountId: string | null;
  teachingDirection: string | null;
  qualification: string | null;
  phone: string | null;
  email: string | null;
  status: string;
}

export interface ClassView {
  classId: string;
  classCode: string;
  name: string;
  headTeacherId: string | null;
  courseVersionId: string | null;
  status: string;
}

export interface StudentView {
  studentId: string;
  studentNo: string;
  name: string;
  major: string | null;
  phone: string | null;
  email: string | null;
  accountId: string | null;
  classId: string | null;
  status: string;
  unassigned: boolean;
}

export interface RosterView {
  classInfo: ClassView;
  headTeacher: TeacherView | null;
  students: StudentView[];
}

export interface TeacherCreateRequest {
  employeeNo: string;
  name: string;
  accountId?: string;
  teachingDirection?: string;
  qualification?: string;
  phone?: string;
  email?: string;
}

export interface ClassCreateRequest {
  classCode: string;
  name: string;
  headTeacherId?: string;
  courseVersionId?: string;
}

export interface StudentCreateRequest {
  studentNo: string;
  name: string;
  major?: string;
  phone?: string;
  email?: string;
  accountId?: string;
  classId?: string;
}

export interface CourseVersionView {
  courseVersionId: string;
  versionCode: string;
  name: string;
  status: string;
  publishedAt: string | null;
}

export interface CourseVersionRequest {
  versionCode: string;
  name: string;
}

export type OutlineLevel = 'STAGE' | 'TOPIC' | 'CHAPTER' | 'LESSON';

export interface OutlineItemView {
  itemId: string;
  courseVersionId: string;
  parentId: string | null;
  level: OutlineLevel;
  name: string;
  coreTechnology: string | null;
  standardHours: number;
  sortOrder: number;
  status: string;
  aiReviewed: boolean;
}

export interface OutlineItemRequest {
  courseVersionId: string;
  parentId?: string;
  level: OutlineLevel;
  name: string;
  coreTechnology?: string;
  standardHours: number;
  sortOrder?: number;
  aiReviewed?: boolean;
}

export interface OutlineImportRow {
  level: OutlineLevel;
  parentId?: string;
  parentName?: string;
  name: string;
  coreTechnology?: string;
  standardHours: number;
  sortOrder?: number;
  aiReviewed?: boolean;
}

export interface OutlineImportRequest {
  rows: OutlineImportRow[];
}

export interface OutlineImportView {
  created: number;
  skipped: number;
  skippedNames: string[];
  items: OutlineItemView[];
}

export interface OutlineExportFilter {
  keyword?: string;
  level?: OutlineLevel | '';
  status?: string;
  aiReviewed?: boolean;
}

export interface CoursePublicationView {
  courseVersionId: string;
  versionCode: string;
  name: string;
  stageCount: number;
  topicCount: number;
  chapterCount: number;
  lessonCount: number;
  totalHours: number;
  publishedAt: string | null;
}

/** 甲03 换版：从已发布版本复制出的修订稿（DRAFT）。 */
export interface CourseVersionRevisionView {
  courseVersionId: string;
  versionCode: string;
  name: string;
  status: string;
  sourceCourseVersionId: string;
  sourceVersionCode: string;
  copiedItems: number;
  items: OutlineItemView[];
  createdAt: string;
}

/** 甲03 换版对比：目录项差异类型。 */
export type OutlineDiffType = 'ADDED' | 'REMOVED' | 'MOVED' | 'MODIFIED' | 'UNCHANGED';

export interface CourseVersionRef {
  courseVersionId: string;
  versionCode: string;
  name: string;
  status: string;
  publishedAt: string | null;
}

/** 版本课时汇总：只统计参与发布的目录项，与整稿发布同一口径。 */
export interface CourseVersionSummary {
  stageCount: number;
  topicCount: number;
  chapterCount: number;
  lessonCount: number;
  totalHours: number;
}

export interface OutlineFieldChange {
  field: 'standardHours' | 'coreTechnology' | 'status' | 'aiReviewed' | string;
  baseValue: string | null;
  targetValue: string | null;
}

export interface OutlineDiffEntry {
  changeType: OutlineDiffType;
  level: OutlineLevel;
  name: string;
  path: string;
  basePath: string | null;
  targetPath: string | null;
  changedFields: OutlineFieldChange[];
}

export interface CourseVersionCompareView {
  base: CourseVersionRef;
  target: CourseVersionRef;
  baseSummary: CourseVersionSummary;
  targetSummary: CourseVersionSummary;
  hoursDelta: number;
  counts: {
    added: number;
    removed: number;
    moved: number;
    modified: number;
    unchanged: number;
  };
  changes: OutlineDiffEntry[];
}

export interface TrainingPlanView {
  trainingPlanId: string;
  classId: string;
  courseVersionId: string;
  name: string;
  status: string;
}

export interface TrainingPlanRequest {
  classId: string;
  courseVersionId: string;
  name: string;
}

export interface TeacherAssignmentView {
  assignmentId: string;
  trainingPlanId: string;
  outlineItemId: string;
  teacherId: string;
  status: string;
}

export interface TeacherAssignmentRequest {
  trainingPlanId: string;
  outlineItemId: string;
  teacherId: string;
}

export interface SessionView {
  sessionId: string;
  trainingPlanId: string;
  classId: string;
  teacherId: string;
  outlineItemId: string;
  classroom: string;
  sessionDate: string;
  startTime: string;
  endTime: string;
  status: string;
}

export interface SessionRequest {
  trainingPlanId: string;
  outlineItemId: string;
  teacherId: string;
  classroom: string;
  sessionDate: string;
  startTime: string;
  endTime: string;
}

export interface SessionRescheduleRequest {
  classroom: string;
  sessionDate: string;
  startTime: string;
  endTime: string;
  reason: string;
}

export interface RescheduleRecordView {
  rescheduleId: string;
  sessionId: string;
  oldSessionDate: string;
  oldStartTime: string;
  oldEndTime: string;
  oldClassroom: string;
  newSessionDate: string;
  newStartTime: string;
  newEndTime: string;
  newClassroom: string;
  reason: string;
  operator: string;
  createdAt: string;
}

export interface ProjectResourceView {
  resourceId: string;
  resourceCode: string;
  name: string;
  repoUrl: string | null;
  status: string;
}

export interface ResourceVersionView {
  resourceVersionId: string;
  resourceId: string;
  versionNo: number;
  checklist: string;
  fileRefIds: string | null;
  status: string;
}

export interface ResourceDeliveryView {
  deliveryId: string;
  resourceVersionId: string;
  resourceName: string;
  versionNo: number;
  repoUrl: string | null;
  checklist: string;
  fileRefIds: string | null;
  classId: string;
  teacherId: string;
  courseVersionId: string | null;
  outlineItemId: string | null;
  status: string;
  deliveredAt: string | null;
}

/** 甲07 课程草案（后端 CourseDraftView 契约）：未核对条目不进入正式稿。 */
export interface CourseDraftView {
  courseVersionId: string;
  versionCode: string;
  invocationId: string | null;
  taskId: string | null;
  simulated: boolean;
  unreviewedCount: number;
  outlineItems: OutlineItemView[];
}

/** 甲07 人工核对结果（后端 DraftReviewView 契约）。 */
export interface CourseDraftReviewView {
  courseVersionId: string;
  reviewedCount: number;
  unreviewedCount: number;
  canPublish: boolean;
}
