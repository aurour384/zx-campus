import { http } from '@/api/http';
import type {
  AiWorkflow,
  AiWorkflowRunResult,
  AiWorkflowStep,
  AiWorkflowVerifyResult,
} from '../types';

export async function fetchAiWorkflows(): Promise<AiWorkflow[]> {
  const { data } = await http.get<AiWorkflow[]>('/insight/ai-workflows');
  return data;
}

export async function fetchAiWorkflowDetail(id: number): Promise<AiWorkflow> {
  const { data } = await http.get<AiWorkflow>(`/insight/ai-workflows/${id}`);
  return data;
}

export async function createAiWorkflow(payload: {
  workflowCode: string;
  name: string;
  purpose: string;
  scene?: string;
}): Promise<AiWorkflow> {
  const { data } = await http.post<AiWorkflow>('/insight/ai-workflows', payload);
  return data;
}

export async function saveAiWorkflowSteps(id: number, steps: AiWorkflowStep[]): Promise<AiWorkflow> {
  const { data } = await http.put<AiWorkflow>(`/insight/ai-workflows/${id}/steps`, { steps });
  return data;
}

export async function verifyAiWorkflow(id: number, operator: string): Promise<AiWorkflowVerifyResult> {
  const { data } = await http.post<AiWorkflowVerifyResult>(`/insight/ai-workflows/${id}/verify`, { operator });
  return data;
}

export async function publishAiWorkflow(id: number, operator: string): Promise<AiWorkflow> {
  const { data } = await http.post<AiWorkflow>(`/insight/ai-workflows/${id}/publish`, { operator });
  return data;
}

export async function disableAiWorkflow(id: number, operator: string): Promise<AiWorkflow> {
  const { data } = await http.post<AiWorkflow>(`/insight/ai-workflows/${id}/disable`, { operator });
  return data;
}

export async function invokeAiWorkflow(id: number, bizId: string): Promise<AiWorkflowRunResult> {
  const { data } = await http.post<AiWorkflowRunResult>(`/insight/ai-workflows/${id}/invoke`, { bizId });
  return data;
}
