export interface BatchItem {
  batchItemId: string;
  itemCode: string;
  itemName: string;
  itemType: string;
  required: boolean;
  sortNo: number;
  remark: string | null;
}

export interface BatchReceiver {
  studentId: string;
  studentName: string;
  classId: string;
  receivedAt: string | null;
  revokedAt: string | null;
}

export interface BatchView {
  batchId: string;
  batchNo: string;
  classId: string;
  courseVersionId: string | null;
  sessionId: string | null;
  teacherId: string;
  title: string;
  taskDescription: string;
  evaluationCriteria: string | null;
  referenceRepoUrl: string | null;
  referenceMaterial: string | null;
  independentNote: string | null;
  scopeType: string;
  receiverCount: number;
  status: string;
  publishedAt: string | null;
  dueAt: string;
  version: number;
  items: BatchItem[];
  receivers: BatchReceiver[];
}

export interface BatchSummary {
  batchId: string;
  batchNo: string;
  classId: string;
  title: string;
  scopeType: string;
  status: string;
  dueAt: string;
  publishedAt: string | null;
  receiverCount: number;
  pendingCount: number;
}

export interface SessionRecordView {
  recordId: string;
  sessionId: string;
  classId: string;
  courseVersionId: string;
  teacherId: string;
  plannedStartAt: string | null;
  plannedEndAt: string | null;
  plannedContent: string | null;
  actualStartAt: string;
  actualEndAt: string;
  actualContent: string;
  progressNote: string | null;
  status: string;
  createdAt: string | null;
}

export interface SessionStudentView {
  studentId: string;
  studentName: string;
  completed: boolean;
  completedAt: string | null;
}

export interface StudentProgressView {
  studentId: string;
  classId: string;
  courseVersionId: string | null;
  learned: boolean;
  learnedAt: string | null;
  confirmedBy: string | null;
}

export interface MyAssignmentView {
  batchId: string;
  batchNo: string;
  title: string;
  taskDescription: string;
  scopeType: string;
  dueAt: string;
  publishedAt: string | null;
  mySubmissionId: string | null;
  mySubmissionStatus: string | null;
  myVersionNo: number | null;
  reviewDecision: string | null;
  reviewComment: string | null;
  reviewRequiredFix: string | null;
  reviewedAt: string | null;
  canResubmit: boolean;
  items: Array<{
    batchItemId: string;
    itemCode: string;
    itemName: string;
    itemType: string;
    required: boolean;
    remark: string | null;
  }>;
}

export interface SubmissionReceiptView {
  submissionId: string;
  batchId: string;
  versionNo: number;
  status: string;
  submittedAt: string;
  snapshotSaved: boolean;
  snapshotNote: string | null;
}

export interface PendingSubmissionView {
  submissionId: string;
  studentId: string;
  studentName: string;
  versionNo: number;
  status: string;
  submittedAt: string;
  firstSubmission: boolean;
}

export interface SubmissionDetailView {
  submissionId: string;
  batchId: string;
  studentId: string;
  studentName: string;
  classId: string;
  versionNo: number;
  status: string;
  submittedAt: string;
  summary: string | null;
  repoUrl: string | null;
  branchUrl: string | null;
  snapshotSaved: boolean;
  snapshotNote: string | null;
  latestVersion: boolean;
  resubmittable: boolean;
  items: Array<{
    batchItemId: string;
    itemCode: string | null;
    itemName: string | null;
    itemType: string;
    textContent: string | null;
    fileId: string | null;
    externalUrl: string | null;
    missing: boolean;
  }>;
  versions: Array<{
    submissionId: string;
    versionNo: number;
    previousSubmissionId: string | null;
    status: string;
    submittedAt: string;
    reviews: SubmissionReviewView[];
  }>;
  latestReview: SubmissionReviewView | null;
}

export interface SubmissionReviewView {
  reviewId: string;
  submissionId: string;
  studentId: string;
  versionNo: number;
  decision: string;
  comment: string;
  requiredFix: string | null;
  roundNo: number;
  reviewedAt: string;
  reviewerId: string;
  reviewerName: string | null;
  supersededByReviewId: string | null;
  supersededAt: string | null;
  submissionStatus: string;
}

export interface SubmissionReviewRequest {
  decision: 'PASSED' | 'RETURNED';
  comment: string;
  requiredFix?: string;
}

/** 乙06：课堂疑问与跟进。 */
export interface QuestionFollowupView {
  followupId: string;
  teacherId: string;
  teacherName: string | null;
  content: string;
  createdAt: string | null;
}

export interface ClassQuestionView {
  questionId: string;
  classId: string;
  className: string | null;
  courseVersionId: string | null;
  sessionId: string | null;
  knowledgePoint: string | null;
  studentId: string;
  studentName: string | null;
  content: string;
  status: string;
  createdAt: string | null;
  followups: QuestionFollowupView[];
}

/** 乙07：平台招聘岗位、本人求职材料与匹配结果。 */
export interface JobPositionView {
  positionId: string;
  title: string;
  source: string;
  duties: string;
  skillRequirements: string;
  status: string;
  updatedAt: string | null;
}

export interface JobMaterialCandidateView {
  materialType: string;
  refId: string;
  label: string;
  detail: string | null;
}

export interface JobMaterialView {
  materialId: string;
  materialType: string;
  refId: string;
  label: string;
  createdAt: string | null;
}

export interface JobMatchView {
  id: number;
  positionId: string | null;
  positionTitle: string | null;
  positionSource: string | null;
  jobRequirement: string | null;
  materials: string[];
  resultText: string;
  evidenceBasis: string;
  evidenceGaps: string;
  simulated: boolean;
  createdAt: string | null;
}

/** 3.16 学习与求职辅助结果（只返回本人；simulated 为 true 时必须如实标注）。 */
export interface LearningAssistRecordView {
  id: string;
  serviceType: 'QA' | 'INTERVIEW' | 'RESUME';
  positionRef: string | null;
  positionTitle: string | null;
  positionSource: string | null;
  jobRequirement: string | null;
  selectedMaterials: string[];
  resultText: string;
  evidenceBasis: string;
  evidenceGaps: string;
  simulated: boolean;
  createdAt: string | null;
}

/** 乙05：成长履历（老师确认的进度与已提交作品并列）。 */
export interface GrowthProgressView {
  courseVersionId: string | null;
  courseVersionName: string | null;
  learned: boolean;
  learnedAt: string | null;
  confirmedBy: string | null;
  confirmedByName: string | null;
  updatedAt: string | null;
}

export interface GrowthWorkView {
  submissionId: string;
  batchId: string;
  batchNo: string | null;
  batchTitle: string | null;
  classId: string;
  courseVersionId: string | null;
  sessionId: string | null;
  teacherId: string | null;
  teacherName: string | null;
  versionNo: number;
  status: string;
  submittedAt: string | null;
  summary: string | null;
  repoUrl: string | null;
  branchUrl: string | null;
  snapshotSaved: boolean;
  snapshotNote: string | null;
  items: Array<{
    itemCode: string | null;
    itemName: string | null;
    itemType: string;
    textContent: string | null;
    fileId: string | null;
    externalUrl: string | null;
    missing: boolean;
  }>;
  reviews: Array<{
    reviewId: string;
    decision: string;
    comment: string;
    requiredFix: string | null;
    roundNo: number;
    reviewedAt: string | null;
    reviewerId: string;
    reviewerName: string | null;
    superseded: boolean;
  }>;
}

export interface GrowthResumeView {
  studentId: string;
  studentName: string | null;
  classId: string;
  progress: GrowthProgressView[];
  works: GrowthWorkView[];
}

/** 甲06：备课资料（一类型一版本）。 */
export interface LessonPrepMaterialView {
  id: string;
  materialType: string;
  typeLabel: string;
  fileName: string;
  fileId: string | null;
  versionNo: number;
  uploadedAt: string;
}

/** 甲06：随送审产生的建议；late=1 表示确认后才收到的迟到建议，不改写确认版。 */
export interface LessonPrepReviewView {
  id: string;
  reviewType: string;
  content: string;
  late: boolean;
  materialId: string | null;
  createdAt: string;
}

/** 甲06：备课包详情，送审版/最新版/确认版分别返回。 */
export interface LessonPrepView {
  id: string;
  prepNo: string;
  classId: string;
  teacherId: string | null;
  title: string;
  status: string;
  requiredTypes: string[];
  materials: LessonPrepMaterialView[];
  latestSnapshot: Record<string, LessonPrepMaterialView>;
  submittedSnapshot: Record<string, string>;
  confirmedSnapshot: Record<string, string>;
  reviews: LessonPrepReviewView[];
  submittedAt: string | null;
  confirmedAt: string | null;
  /** 备课包最近更新时间，用于判断送审后是否又补交了新材料（可重送）。 */
  updatedAt: string | null;
}

export interface LessonPrepCreateRequest {
  classId: string;
  title: string;
  requiredTypes: string[];
}

export interface LessonMaterialRequest {
  materialType: string;
  fileName: string;
  fileId?: string;
}
