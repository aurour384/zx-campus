import { http } from '@/api/http';
import { ensureCsrfCookie } from './auth';
import type { FileObjectView } from '../types';

export async function fetchFiles(): Promise<FileObjectView[]> {
  const { data } = await http.get<FileObjectView[]>('/platform/files');
  return data;
}

export async function uploadFile(
  file: File,
  purpose: string,
  classId?: string,
): Promise<FileObjectView> {
  await ensureCsrfCookie();
  const form = new FormData();
  form.append('file', file);
  form.append('purpose', purpose);
  if (classId && classId.trim()) {
    form.append('classId', classId.trim());
  }
  const { data } = await http.post<FileObjectView>('/platform/files', form);
  return data;
}

export function fileDownloadUrl(fileId: string): string {
  return `/api/v1/platform/files/${encodeURIComponent(fileId)}/content`;
}

export async function cleanupFile(fileId: string): Promise<FileObjectView> {
  await ensureCsrfCookie();
  const { data } = await http.delete<FileObjectView>(`/platform/files/${encodeURIComponent(fileId)}`);
  return data;
}
