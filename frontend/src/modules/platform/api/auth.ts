import { http } from '@/api/http';
import type { CurrentUser, LoginPayload } from '../types';

/** 公共 `/csrf` 端点在响应中下发 XSRF-TOKEN Cookie，http 拦截器会自动把它回传到请求头。 */
export async function ensureCsrfCookie(): Promise<void> {
  await http.get('/csrf');
}

export async function login(payload: LoginPayload): Promise<CurrentUser> {
  await ensureCsrfCookie();
  const { data } = await http.post<CurrentUser>('/auth/login', payload);
  return data;
}

export async function logout(): Promise<void> {
  await ensureCsrfCookie();
  await http.post('/auth/logout');
}

export async function fetchCurrentUser(): Promise<CurrentUser> {
  const { data } = await http.get<CurrentUser>('/auth/me');
  return data;
}

export async function switchRole(roleCode: string): Promise<CurrentUser> {
  await ensureCsrfCookie();
  const { data } = await http.post<CurrentUser>('/auth/switch-role', { roleCode });
  return data;
}
