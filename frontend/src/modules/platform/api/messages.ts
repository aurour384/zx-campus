import { http } from '@/api/http';
import { ensureCsrfCookie } from './auth';
import type { MessageView } from '../types';

export async function fetchMessages(filter = 'all'): Promise<MessageView[]> {
  const { data } = await http.get<MessageView[]>('/platform/messages', { params: { filter } });
  return data;
}

export async function markMessageRead(messageId: string): Promise<MessageView> {
  await ensureCsrfCookie();
  const { data } = await http.post<MessageView>(`/platform/messages/${messageId}/read`);
  return data;
}

export async function completeMessage(messageId: string): Promise<MessageView> {
  await ensureCsrfCookie();
  const { data } = await http.post<MessageView>(`/platform/messages/${messageId}/complete`);
  return data;
}
