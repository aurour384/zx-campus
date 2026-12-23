import { http } from '@/api/http';
import type {
  CreateTeachingIssuePayload,
  ReviewTeachingIssuePayload,
  SubmitTeachingEvidencePayload,
  TeachingIssue,
  TeachingIssueStatus,
} from '../types';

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
