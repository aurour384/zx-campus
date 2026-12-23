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
  id: number;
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
  adoptedAttemptId: number | null;
  adoptedOutput: string | null;
  confirmedBy: string | null;
  confirmedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AiAttempt {
  id: number;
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
