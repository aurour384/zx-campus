export type StudentStatus = 'PENDING_SUBMIT' | 'PENDING_REVIEW' | 'RETURNED' | 'PASSED';

export interface RateView {
  numerator: number;
  denominator: number;
  percent: number | null;
}

export interface FirstReviewView {
  averageMinutes: number | null;
  reviewedStudentCount: number;
  pendingReviewCount: number;
}

export interface BatchSummary {
  batchId: string;
  batchName: string;
  className: string;
  courseName: string;
  deadline: string;
  receivedCount: number;
  simulated: boolean;
  dataSource: string;
}

export interface BatchStatistics {
  batchId: string;
  batchName: string;
  className: string;
  courseName: string;
  deadline: string;
  simulated: boolean;
  dataSource: string;
  receivedCount: number;
  submissionCount: number;
  submittedCount: number;
  resubmissionCount: number;
  passedCount: number;
  pendingSubmitCount: number;
  pendingReviewCount: number;
  returnedCount: number;
  submitRate: RateView;
  passRate: RateView;
  firstReview: FirstReviewView;
}

export interface StudentRow {
  studentId: string;
  studentNo: string;
  studentName: string;
  status: StudentStatus;
  latestVersionNo: number | null;
  submissionCount: number;
  firstSubmittedAt: string | null;
  lastSubmittedAt: string | null;
  firstReviewDecidedAt: string | null;
}

export interface StudentPage {
  total: number;
  page: number;
  pageSize: number;
  items: StudentRow[];
}

export interface ReviewView {
  result: 'PASSED' | 'RETURNED';
  decidedAt: string | null;
  comment: string | null;
}

export interface SubmissionVersion {
  versionNo: number;
  submittedAt: string | null;
  review: ReviewView | null;
}

export interface StudentDetail {
  studentId: string;
  studentNo: string;
  studentName: string;
  status: StudentStatus;
  submissionCount: number;
  firstSubmittedAt: string | null;
  firstReviewDecidedAt: string | null;
  versions: SubmissionVersion[];
}

export type AiInvocationStatus = 'PENDING' | 'PROCESSING' | 'SUCCEEDED' | 'FAILED' | 'MANUAL_HANDLED';

export interface AiInvocation {
  id: string;
  bizType: string;
  bizId: string;
  capabilityCode: string;
  capabilityVersion: string;
  inputVersion: string | null;
  initiatorId: string;
  status: AiInvocationStatus;
  resultTarget: string | null;
  simulated: boolean;
  errorCode: string | null;
  errorMessage: string | null;
  adoptedAttemptId: string | null;
  adoptedOutput: string | null;
  confirmedBy: string | null;
  confirmedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AiAttempt {
  id: string;
  attemptNo: number;
  status: 'SUCCEEDED' | 'FAILED';
  simulated: boolean;
  output: string | null;
  errorCode: string | null;
  errorMessage: string | null;
  lateResult: boolean;
  startedAt: string;
  finishedAt: string | null;
}

export interface AiInvocationDetail {
  invocation: AiInvocation;
  attempts: AiAttempt[];
  /** 最近一次异步任务编号（PR #43 异步任务化后返回；旧接口无此字段） */
  taskId?: string | null;
}

export interface CreateAiInvocationPayload {
  bizType: string;
  bizId: string;
  capabilityCode: string;
  capabilityVersion: string;
  inputVersion?: string;
  initiatorId: string;
  resultTarget?: string;
  inputPayload?: string;
}

export type AiSkillStatus = 'DRAFT' | 'TEST_PASSED' | 'TEST_FAILED' | 'PUBLISHED' | 'DISABLED';

export interface AiSkillVersion {
  id: number;
  version: string;
  status: AiSkillStatus;
  configText: string | null;
  testOutput: string | null;
  testFailureReason: string | null;
  testedBy: string | null;
  testedAt: string | null;
  simulated: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface AiSkill {
  id: number;
  agentCode: string;
  agentName: string;
  skillCode: string;
  name: string;
  purpose: string;
  allowedMaterials: string | null;
  returnTarget: string | null;
  publishedVersion: string | null;
  latestVersion: string | null;
  latestStatus: AiSkillStatus | null;
  versions: AiSkillVersion[];
}

export interface CreateAiSkillPayload {
  agentCode: string;
  agentName: string;
  skillCode: string;
  name: string;
  purpose: string;
  allowedMaterials?: string;
  returnTarget?: string;
}

export type AiWorkflowStatus = 'DRAFT' | 'VERIFIED' | 'VERIFY_FAILED' | 'PUBLISHED' | 'DISABLED';

export interface AiWorkflowStep {
  stepOrder: number;
  skillCode: string;
  skillVersion: string;
  inputSource: string;
  outputTarget: string;
}

export interface AiWorkflow {
  id: number;
  workflowCode: string;
  name: string;
  purpose: string;
  scene: string | null;
  status: AiWorkflowStatus;
  verifiedBy: string | null;
  verifiedAt: string | null;
  verifyMessage: string | null;
  publishedBy: string | null;
  publishedAt: string | null;
  disabledBy: string | null;
  disabledAt: string | null;
  createdAt: string;
  updatedAt: string;
  steps: AiWorkflowStep[];
}

export interface AiWorkflowStepCheck {
  stepOrder: number;
  skillCode: string;
  skillVersion: string;
  inputSource: string;
  outputTarget: string;
  success: boolean;
  output: string | null;
  errorMessage: string | null;
  simulated: boolean;
}

export interface AiWorkflowVerifyResult {
  workflow: AiWorkflow;
  checks: AiWorkflowStepCheck[];
}

export interface AiWorkflowStepRun {
  stepOrder: number;
  skillCode: string;
  skillVersion: string;
  outputTarget: string;
  success: boolean;
  output: string | null;
  errorCode: string | null;
  errorMessage: string | null;
  simulated: boolean;
}

export interface AiWorkflowRunResult {
  workflowId: number;
  workflowCode: string;
  success: boolean;
  steps: AiWorkflowStepRun[];
}

export type TeachingIssueStatus = 'ASSIGNED' | 'EVIDENCE_SUBMITTED' | 'CLOSED';
export type EvidenceOutcome = 'PENDING' | 'ACCEPTED' | 'NOT_ACCEPTED';

export interface TeachingEvidence {
  id: number;
  evidenceType: string;
  evidenceRef: string;
  description: string | null;
  submittedBy: string;
  outcome: EvidenceOutcome;
  submittedAt: string;
  reviewedAt: string | null;
}

export interface TeachingIssue {
  id: number;
  scopeType: string;
  scopeRef: string;
  title: string;
  description: string | null;
  recordType: string;
  recordRef: string;
  teacherId: string;
  requirement: string;
  status: TeachingIssueStatus;
  createdBy: string;
  followUpReason: string | null;
  closedBy: string | null;
  closedAt: string | null;
  closeType: string | null;
  closeNote: string | null;
  createdAt: string;
  updatedAt: string;
  evidences: TeachingEvidence[];
}

export interface CreateTeachingIssuePayload {
  scopeType: string;
  scopeRef: string;
  title: string;
  description?: string;
  recordType: string;
  recordRef: string;
  teacherId: string;
  requirement: string;
  operator: string;
}

export interface SubmitTeachingEvidencePayload {
  evidenceType: string;
  evidenceRef: string;
  description?: string;
  operator: string;
}

export interface ReviewTeachingIssuePayload {
  operator: string;
  decision: 'CLOSE' | 'CONTINUE_FOLLOW_UP' | 'CLOSE_NO_IMPROVEMENT';
  note?: string;
}

/** 丙01 · A16 管理待办「改进」栏：丙02 未办结改进任务（已指派未提交落实说明 / 已提交待管理者办结） */
export type ImprovementProgress = 'PENDING_EVIDENCE' | 'PENDING_CLOSE';

export interface ImprovementTask {
  id: number;
  title: string;
  description: string | null;
  teacherId: string;
  teacherName: string;
  scopeType: string;
  scopeRef: string;
  scopeLabel: string;
  recordType: string;
  recordRef: string;
  requirement: string;
  status: 'ASSIGNED' | 'EVIDENCE_SUBMITTED';
  progress: ImprovementProgress;
  followUpReason: string | null;
  classIds: string[];
  classNames: string[];
  courseVersionIds: string[];
  courseNames: string[];
  createdAt: string;
  updatedAt: string;
}

export interface ImprovementCounts {
  open: number;
  pendingEvidence: number;
  pendingClose: number;
}

export interface ImprovementOption {
  id: string;
  label: string;
}

export interface ImprovementFilterOptions {
  classes: ImprovementOption[];
  courses: ImprovementOption[];
  batches: ImprovementOption[];
}

export interface ImprovementPage {
  total: number;
  page: number;
  pageSize: number;
  counts: ImprovementCounts;
  options: ImprovementFilterOptions;
  items: ImprovementTask[];
}
