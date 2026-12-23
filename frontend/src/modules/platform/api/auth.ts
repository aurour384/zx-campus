import { clearCsrfToken, http, setCsrfToken } from '@/api/http';
import type { CsrfTokenResponse, CurrentUser, LoginPayload } from '../types';

export async function fetchCsrfToken(): Promise<CsrfTokenResponse> {
  const { data } = await http.get<CsrfTokenResponse>('/auth/csrf');
  setCsrfToken(data.token, data.headerName);
  return data;
}

export async function login(payload: LoginPayload): Promise<CurrentUser> {
  await fetchCsrfToken();
  const { data } = await http.post<CurrentUser>('/auth/login', payload);
  return data;
}

export async function logout(): Promise<void> {
  await fetchCsrfToken();
  await http.post('/auth/logout');
  clearCsrfToken();
}

export async function fetchCurrentUser(): Promise<CurrentUser> {
  const { data } = await http.get<CurrentUser>('/auth/me');
  return data;
}
