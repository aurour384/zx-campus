import { http } from '@/api/http';
import type {
  AiInvocation,
  AiInvocationDetail,
  AiInvocationStatus,
  AiAttempt,
  CreateAiInvocationPayload,
} from '../types';

export interface AiInvocationQuery {
  bizType?: string;
  bizId?: string;
  status?: AiInvocationStatus;
}

export async function fetchAiInvocations(query: AiInvocationQuery): Promise<AiInvocation[]> {
  const { data } = await http.get<AiInvocation[]>('/insight/ai-invocations', {
    params: {
      bizType: query.bizType || undefined,
      bizId: query.bizId || undefined,
      status: query.status || undefined,
    },
  });
  return data;
}

export async function fetchAiInvocationDetail(id: string): Promise<AiInvocationDetail> {
  const { data } = await http.get<AiInvocationDetail>(`/insight/ai-invocations/${id}`);
  return data;
}

export async function createAiInvocation(payload: CreateAiInvocationPayload): Promise<AiInvocationDetail> {
  const { data } = await http.post<AiInvocationDetail>('/insight/ai-invocations', payload);
  return data;
}

export async function retryAiInvocation(id: string): Promise<AiInvocationDetail> {
  const { data } = await http.post<AiInvocationDetail>(`/insight/ai-invocations/${id}/retry`);
  return data;
}

export async function confirmAiInvocation(
  id: string,
  payload: { operator: string; output?: string },
): Promise<AiInvocationDetail> {
  const { data } = await http.post<AiInvocationDetail>(`/insight/ai-invocations/${id}/confirm`, payload);
  return data;
}

export async function recordLateResult(
  id: string,
  payload: { output: string; simulated: boolean },
): Promise<AiInvocationDetail> {
  const { data } = await http.post<AiInvocationDetail>(`/insight/ai-invocations/${id}/late-result`, payload);
  return data;
}

export type { AiAttempt };
