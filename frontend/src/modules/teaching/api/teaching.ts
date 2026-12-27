import { http } from '@/api/http';
import type {
  BatchSummary,
  BatchView,
  ClassQuestionView,
  JobMatchView,
  JobMaterialCandidateView,
  JobMaterialView,
  JobPositionView,
  LearningAssistRecordView,
  LessonMaterialRequest,
  MyAssignmentView,
  PendingSubmissionView,
  SessionRecordView,
  SessionStudentView,
  StudentProgressView,
  SubmissionDetailView,
  SubmissionReceiptView,
  SubmissionReviewRequest,
  SubmissionReviewView,
  LessonPrepCreateRequest,
  LessonPrepReviewView,
  LessonPrepView,
  GrowthResumeView,
} from '../types';

export interface BatchItemRequest {
  itemCode: string;
  itemName: string;
  itemType: string;
  required: boolean;
  sortNo: number;
  remark?: string;
}

export interface BatchCreateRequest {
  classId: string;
  sessionId?: string;
  title: string;
  taskDescription: string;
  evaluationCriteria?: string;
  referenceRepoUrl?: string;
  independentNote?: string;
  scopeType: string;
  dueAt: string;
  items: BatchItemRequest[];
  receiverStudentIds: string[];
}

export async function createBatch(request: BatchCreateRequest): Promise<BatchView> {
  const { data } = await http.post<BatchView>('/teaching/assignment-batches', request);
  return data;
}

export async function publishBatch(batchId: string): Promise<{ status: string; receiverCount: number }> {
  const { data } = await http.post(`/teaching/assignment-batches/${encodeURIComponent(batchId)}/publish`);
  return data;
}

export async function patchBatch(
  batchId: string,
  request: { dueAt?: string; reason?: string; version?: number },
): Promise<BatchView> {
  const { data } = await http.patch<BatchView>(
    `/teaching/assignment-batches/${encodeURIComponent(batchId)}`,
    request,
  );
  return data;
}

export async function fetchBatches(classId?: string): Promise<BatchSummary[]> {
  const { data } = await http.get<BatchSummary[]>('/teaching/assignment-batches', {
    params: classId ? { classId } : undefined,
  });
  return data;
}

export async function fetchBatch(batchId: string): Promise<BatchView> {
  const { data } = await http.get<BatchView>(
    `/teaching/assignment-batches/${encodeURIComponent(batchId)}`,
  );
  return data;
}

export interface SessionRecordRequest {
  classId: string;
  plannedStartAt?: string;
  plannedEndAt?: string;
  plannedContent?: string;
  actualStartAt: string;
  actualEndAt: string;
  actualContent: string;
  progressNote?: string;
}

export async function recordSession(sessionId: string, request: SessionRecordRequest): Promise<SessionRecordView> {
  const { data } = await http.post<SessionRecordView>(
    `/teaching/sessions/${encodeURIComponent(sessionId)}/records`,
    request,
  );
  return data;
}

export async function fetchSessionRecords(sessionId: string): Promise<SessionRecordView[]> {
  const { data } = await http.get<SessionRecordView[]>(
    `/teaching/sessions/${encodeURIComponent(sessionId)}/records`,
  );
  return data;
}

export async function correctSessionRecord(
  recordId: string,
  request: { actualStartAt?: string; actualEndAt?: string; actualContent?: string; progressNote?: string; reason: string },
): Promise<SessionRecordView> {
  const { data } = await http.post<SessionRecordView>(
    `/teaching/session-records/${encodeURIComponent(recordId)}/corrections`,
    request,
  );
  return data;
}

export async function fetchSessionStudents(recordId: string): Promise<SessionStudentView[]> {
  const { data } = await http.get<SessionStudentView[]>(
    `/teaching/session-records/${encodeURIComponent(recordId)}/students`,
  );
  return data;
}

export async function confirmSessionStudent(
  recordId: string,
  studentId: string,
): Promise<SessionStudentView> {
  const { data } = await http.post<SessionStudentView>(
    `/teaching/session-records/${encodeURIComponent(recordId)}/students/${encodeURIComponent(studentId)}/completion`,
  );
  return data;
}

export async function confirmLearned(
  studentId: string,
  classId: string,
  learned: boolean,
): Promise<StudentProgressView> {
  const { data } = await http.post<StudentProgressView>(
    `/teaching/progress/students/${encodeURIComponent(studentId)}/learned`,
    { classId, learned },
  );
  return data;
}

export async function fetchStudentProgress(studentId: string): Promise<StudentProgressView> {
  const { data } = await http.get<StudentProgressView>(
    `/teaching/progress/students/${encodeURIComponent(studentId)}`,
  );
  return data;
}

export async function fetchMyProgress(): Promise<StudentProgressView> {
  const { data } = await http.get<StudentProgressView>('/teaching/progress/me');
  return data;
}

export async function fetchMyAssignments(): Promise<MyAssignmentView[]> {
  const { data } = await http.get<MyAssignmentView[]>('/teaching/assignments/mine');
  return data;
}

export interface SubmissionRequest {
  summary?: string;
  repoUrl?: string;
  branchUrl?: string;
  items: Array<{ batchItemId: string; textContent?: string; fileId?: string; externalUrl?: string }>;
}

export async function submitAssignment(
  batchId: string,
  request: SubmissionRequest,
): Promise<SubmissionReceiptView> {
  const { data } = await http.post<SubmissionReceiptView>(
    `/teaching/assignment-batches/${encodeURIComponent(batchId)}/submissions`,
    request,
  );
  return data;
}

export async function fetchPendingSubmissions(
  batchId: string,
  status?: string,
): Promise<PendingSubmissionView[]> {
  const { data } = await http.get<PendingSubmissionView[]>(
    `/teaching/assignment-batches/${encodeURIComponent(batchId)}/submissions`,
    { params: status ? { status } : undefined },
  );
  return data;
}

export async function fetchSubmissionDetail(
  batchId: string,
  submissionId: string,
): Promise<SubmissionDetailView> {
  const { data } = await http.get<SubmissionDetailView>(
    `/teaching/assignment-batches/${encodeURIComponent(batchId)}/submissions/${encodeURIComponent(submissionId)}`,
  );
  return data;
}

export async function reviewSubmission(
  batchId: string,
  submissionId: string,
  request: SubmissionReviewRequest,
): Promise<SubmissionReviewView> {
  const { data } = await http.post<SubmissionReviewView>(
    `/teaching/assignment-batches/${encodeURIComponent(batchId)}/submissions/${encodeURIComponent(submissionId)}/reviews`,
    request,
  );
  return data;
}

export interface ClassQuestionRequest {
  courseVersionId?: string;
  sessionId?: string;
  knowledgePoint?: string;
  content: string;
}

export async function askQuestion(request: ClassQuestionRequest): Promise<ClassQuestionView> {
  const { data } = await http.post<ClassQuestionView>('/teaching/class-questions', request);
  return data;
}

export async function fetchMyQuestions(): Promise<ClassQuestionView[]> {
  const { data } = await http.get<ClassQuestionView[]>('/teaching/class-questions/mine');
  return data;
}

export async function fetchClassQuestions(params: {
  classId?: string;
  courseVersionId?: string;
  sessionId?: string;
  status?: string;
}): Promise<ClassQuestionView[]> {
  const { data } = await http.get<ClassQuestionView[]>('/teaching/class-questions', { params });
  return data;
}

export async function followUpQuestion(
  questionId: string,
  content: string,
): Promise<ClassQuestionView> {
  const { data } = await http.post<ClassQuestionView>(
    `/teaching/class-questions/${encodeURIComponent(questionId)}/followups`,
    { content },
  );
  return data;
}

export interface JobPositionRequest {
  title: string;
  source: string;
  duties: string;
  skillRequirements: string;
  status?: string;
}

export async function fetchJobPositions(): Promise<JobPositionView[]> {
  const { data } = await http.get<JobPositionView[]>('/teaching/job-positions');
  return data;
}

export async function createJobPosition(request: JobPositionRequest): Promise<JobPositionView> {
  const { data } = await http.post<JobPositionView>('/teaching/job-positions', request);
  return data;
}

export async function updateJobPosition(
  positionId: string,
  request: JobPositionRequest,
): Promise<JobPositionView> {
  const { data } = await http.patch<JobPositionView>(
    `/teaching/job-positions/${encodeURIComponent(positionId)}`,
    request,
  );
  return data;
}

/** 甲06：按班级查备课包；尚未创建时后端返回 404（PREP_NOT_FOUND）。 */
export async function fetchLessonPrep(classId: string): Promise<LessonPrepView> {
  const { data } = await http.get<LessonPrepView>('/teaching/lesson-preps', { params: { classId } });
  return data;
}

export async function createLessonPrep(request: LessonPrepCreateRequest): Promise<LessonPrepView> {
  const { data } = await http.post<LessonPrepView>('/teaching/lesson-preps', request);
  return data;
}

export async function uploadLessonMaterial(
  prepId: string,
  request: LessonMaterialRequest,
): Promise<LessonPrepView> {
  const { data } = await http.post<LessonPrepView>(
    `/teaching/lesson-preps/${encodeURIComponent(prepId)}/materials`,
    request,
  );
  return data;
}

export async function fetchJobMaterialCatalog(): Promise<JobMaterialCandidateView[]> {
  const { data } = await http.get<JobMaterialCandidateView[]>('/teaching/job-materials/catalog');
  return data;
}

export async function fetchMyJobMaterials(): Promise<JobMaterialView[]> {
  const { data } = await http.get<JobMaterialView[]>('/teaching/job-materials/mine');
  return data;
}

export async function selectJobMaterial(
  materialType: string,
  refId: string,
): Promise<JobMaterialView> {
  const { data } = await http.post<JobMaterialView>('/teaching/job-materials', {
    materialType,
    refId,
  });
  return data;
}

export async function removeJobMaterial(materialId: string): Promise<void> {
  await http.delete(`/teaching/job-materials/${encodeURIComponent(materialId)}`);
}

export async function matchJob(request: {
  positionId?: string;
  jobRequirement?: string;
  materialIds: string[];
}): Promise<JobMatchView> {
  const { data } = await http.post<JobMatchView>('/teaching/job-materials/match', request);
  return data;
}

export async function fetchMyJobMatches(): Promise<JobMatchView[]> {
  const { data } = await http.get<JobMatchView[]>('/teaching/job-materials/matches');
  return data;
}

export async function submitLessonPrep(prepId: string): Promise<LessonPrepView> {
  const { data } = await http.post<LessonPrepView>(
    `/teaching/lesson-preps/${encodeURIComponent(prepId)}/submit`,
  );
  return data;
}

export async function confirmLessonPrep(prepId: string): Promise<LessonPrepView> {
  const { data } = await http.post<LessonPrepView>(
    `/teaching/lesson-preps/${encodeURIComponent(prepId)}/confirm`,
  );
  return data;
}

export async function fetchLessonReviews(prepId: string): Promise<LessonPrepReviewView[]> {
  const { data } = await http.get<LessonPrepReviewView[]>(
    `/teaching/lesson-preps/${encodeURIComponent(prepId)}/reviews`,
  );
  return data;
}

export type LearningAssistServiceType = 'qa' | 'interview' | 'resume';

export interface LearningAssistAskRequest {
  materialIds: string[];
  inputText?: string;
  positionId?: string;
  jobRequirement?: string;
}

/** 3.16 学习答疑 / 模拟面试 / 简历辅助：服务结果由丙07 提供，只返回本人。 */
export async function askLearningAssist(
  serviceType: LearningAssistServiceType,
  request: LearningAssistAskRequest,
): Promise<LearningAssistRecordView> {
  const { data } = await http.post<LearningAssistRecordView>(
    `/teaching/learning-assistance/${serviceType}`,
    request,
  );
  return data;
}

export async function fetchLearningAssistRecords(
  serviceType?: string,
): Promise<LearningAssistRecordView[]> {
  const { data } = await http.get<LearningAssistRecordView[]>('/teaching/learning-assistance/records', {
    params: serviceType ? { serviceType } : undefined,
  });
  return data;
}

/** 乙05：本人成长履历（进度与已提交作品并列）。 */
export async function fetchMyGrowthResume(): Promise<GrowthResumeView> {
  const { data } = await http.get<GrowthResumeView>('/teaching/growth-records/me');
  return data;
}

/** 乙05：教师按班级范围、管理员查看指定学生的成长履历。 */
export async function fetchGrowthResume(studentId: string): Promise<GrowthResumeView> {
  const { data } = await http.get<GrowthResumeView>('/teaching/growth-records', {
    params: { studentId },
  });
  return data;
}
