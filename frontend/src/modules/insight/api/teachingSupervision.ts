import { http } from '@/api/http';
import type {
  CreateTeachingIssuePayload,
  ReviewTeachingIssuePayload,
  SubmitTeachingEvidencePayload,
  TeachingIssue,
  TeachingIssueStatus,
} from '../types';

/** 乙侧证据引用（TR-SUBMISSION-* / TR-REVIEW-* / TR-RECORD-*），供丙02 关联原记录与提交改进证据选择。 */
export interface EvidenceReference {
  referenceNo: string;
  recordType: string;
  sourceId?: string;
  classId?: string;
  studentId?: string;
  batchId?: string;
  sessionId?: string;
  title?: string;
  summary?: string;
  occurredAt?: string;
  detailPath?: string;
}

export interface TeachingIssueQuery {
  scopeType?: string;
  scopeRef?: string;
  teacherId?: string;
  status?: TeachingIssueStatus | '';
}

export async function fetchTeachingIssues(query: TeachingIssueQuery): Promise<TeachingIssue[]> {
  const { data } = await http.get<TeachingIssue[]>('/insight/teaching-supervision/issues', {
    params: {
      scopeType: query.scopeType || undefined,
      scopeRef: query.scopeRef || undefined,
      teacherId: query.teacherId || undefined,
      status: query.status || undefined,
    },
  });
  return data;
}

export async function fetchTeachingIssueDetail(id: number): Promise<TeachingIssue> {
  const { data } = await http.get<TeachingIssue>(`/insight/teaching-supervision/issues/${id}`);
  return data;
}

export async function createTeachingIssue(payload: CreateTeachingIssuePayload): Promise<TeachingIssue> {
  const { data } = await http.post<TeachingIssue>('/insight/teaching-supervision/issues', payload);
  return data;
}

export async function submitTeachingEvidence(
  id: number,
  payload: SubmitTeachingEvidencePayload,
): Promise<TeachingIssue> {
  const { data } = await http.post<TeachingIssue>(`/insight/teaching-supervision/issues/${id}/evidence`, payload);
  return data;
}

export async function reviewTeachingIssue(
  id: number,
  payload: ReviewTeachingIssuePayload,
): Promise<TeachingIssue> {
  const { data } = await http.post<TeachingIssue>(`/insight/teaching-supervision/issues/${id}/review`, payload);
  return data;
}

export async function fetchEvidenceReferences(params?: {
  classId?: string;
  batchId?: string;
  limit?: number;
}): Promise<EvidenceReference[]> {
  const { data } = await http.get<EvidenceReference[]>('/teaching/evidence-references', {
    params: {
      classId: params?.classId || undefined,
      batchId: params?.batchId || undefined,
      limit: params?.limit ?? 50,
    },
  });
  return data;
}
