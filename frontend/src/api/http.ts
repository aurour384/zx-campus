import axios, { type InternalAxiosRequestConfig } from 'axios';

interface ApiErrorBody {
  code?: string;
  message?: string;
  traceId?: string;
  missingItemCodes?: string[];
}

export class ApiRequestError extends Error {
  readonly code: string;
  readonly traceId: string | undefined;
  readonly missingItemCodes: string[];

  constructor(message: string, code = 'REQUEST_FAILED', traceId?: string, missingItemCodes: string[] = []) {
    super(message);
    this.name = 'ApiRequestError';
    this.code = code;
    this.traceId = traceId;
    this.missingItemCodes = missingItemCodes;
  }
}

export const SESSION_EXPIRED_EVENT = 'zx:session-expired';
const CSRF_COOKIE = 'XSRF-TOKEN';
const CSRF_HEADER = 'X-XSRF-TOKEN';
const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

export function readCookie(name: string): string | null {
  if (typeof document === 'undefined') return null;
  const entry = document.cookie.split('; ').find((part) => part.startsWith(`${name}=`));
  return entry ? decodeURIComponent(entry.slice(name.length + 1)) : null;
}

/** 变更请求携带 CSRF 双提交令牌；令牌由服务端 CookieCsrfTokenRepository 下发。 */
export function attachCsrfToken(
  config: Pick<InternalAxiosRequestConfig, 'method' | 'headers'>,
): Pick<InternalAxiosRequestConfig, 'method' | 'headers'> {
  const method = config.method?.toUpperCase();
  if (method && !SAFE_METHODS.has(method)) {
    const token = readCookie(CSRF_COOKIE);
    if (token) {
      config.headers.set(CSRF_HEADER, token);
    }
  }
  return config;
}

export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 10000,
  withCredentials: true,
});

http.interceptors.request.use(attachCsrfToken);

http.interceptors.response.use(
  (response) => response,
  (error: unknown) => {
    if (axios.isAxiosError(error)) {
      const body = error.response?.data as ApiErrorBody | undefined;
      // 只有会话失效才清理身份；登录时的 INVALID_CREDENTIALS 也是 401，不能误触会话失效事件。
      if (
        error.response?.status === 401 &&
        body?.code === 'UNAUTHORIZED' &&
        typeof window !== 'undefined'
      ) {
        window.dispatchEvent(new CustomEvent(SESSION_EXPIRED_EVENT));
      }
      return Promise.reject(
        new ApiRequestError(
          body?.message ?? '请求失败，请稍后重试',
          body?.code ?? 'REQUEST_FAILED',
          body?.traceId,
          body?.missingItemCodes,
        ),
      );
    }
    return Promise.reject(error instanceof Error ? error : new Error('请求失败，请稍后重试'));
  },
);
