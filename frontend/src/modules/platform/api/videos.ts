import { http } from '@/api/http';
import { ensureCsrfCookie } from './auth';
import type { VideoView } from '../types';

export async function fetchVideos(): Promise<VideoView[]> {
  const { data } = await http.get<VideoView[]>('/platform/videos');
  return data;
}

export async function uploadVideo(
  file: File,
  sessionId: string,
  classId: string,
): Promise<VideoView> {
  await ensureCsrfCookie();
  const form = new FormData();
  form.append('file', file);
  form.append('sessionId', sessionId);
  form.append('classId', classId);
  const { data } = await http.post<VideoView>('/platform/videos', form);
  return data;
}

export function videoContentUrl(videoId: string): string {
  return `/api/v1/platform/videos/${encodeURIComponent(videoId)}/content`;
}
