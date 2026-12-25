import { http } from '@/api/http';
import type {
  BatchSummary,
  BatchView,
  MyAssignmentView,
  PendingSubmissionView,
  SessionRecordView,
  SessionStudentView,
  StudentProgressView,
  SubmissionDetailView,
  SubmissionReceiptView,
  SubmissionReviewRequest,
  SubmissionReviewView,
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
