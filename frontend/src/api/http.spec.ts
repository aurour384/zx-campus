import { AxiosError, AxiosHeaders, type InternalAxiosRequestConfig } from 'axios';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { attachCsrfToken, http, SESSION_EXPIRED_EVENT } from './http';

describe('http', () => {
  afterEach(() => {
    document.cookie = 'XSRF-TOKEN=; path=/; max-age=0';
    delete http.defaults.adapter;
  });

  it('attaches CSRF header only for unsafe methods', () => {
    document.cookie = 'XSRF-TOKEN=token-123; path=/';
    const post = attachCsrfToken({ method: 'post', headers: new AxiosHeaders() });
    expect(post.headers.get('X-XSRF-TOKEN')).toBe('token-123');

    const get = attachCsrfToken({ method: 'get', headers: new AxiosHeaders() });
    expect(get.headers.get('X-XSRF-TOKEN')).toBeUndefined();
  });

  it('dispatches session expired event and maps 401 to ApiRequestError', async () => {
    const listener = vi.fn();
    window.addEventListener(SESSION_EXPIRED_EVENT, listener);
    http.defaults.adapter = async (config) => {
      throw new AxiosError(
        'Unauthorized',
        'ERR_BAD_REQUEST',
        config as InternalAxiosRequestConfig,
        {},
        {
          status: 401,
          statusText: 'Unauthorized',
          data: { code: 'UNAUTHORIZED', message: '未登录或会话已失效', traceId: 'trace-401' },
          headers: {},
          config: config as InternalAxiosRequestConfig,
        },
      );
    };

    await expect(http.get('/health')).rejects.toMatchObject({
      code: 'UNAUTHORIZED',
      traceId: 'trace-401',
    });
    expect(listener).toHaveBeenCalledTimes(1);
    window.removeEventListener(SESSION_EXPIRED_EVENT, listener);
  });

  it('does not dispatch session expired event for invalid credentials', async () => {
    const listener = vi.fn();
    window.addEventListener(SESSION_EXPIRED_EVENT, listener);
    http.defaults.adapter = async (config) => {
      throw new AxiosError(
        'Unauthorized',
        'ERR_BAD_REQUEST',
        config as InternalAxiosRequestConfig,
        {},
        {
          status: 401,
          statusText: 'Unauthorized',
          data: { code: 'INVALID_CREDENTIALS', message: '账号或密码错误', traceId: 'trace-login' },
          headers: {},
          config: config as InternalAxiosRequestConfig,
        },
      );
    };

    await expect(http.post('/auth/login', { username: 'admin', password: 'wrong' })).rejects.toMatchObject({
      code: 'INVALID_CREDENTIALS',
      traceId: 'trace-login',
    });
    expect(listener).not.toHaveBeenCalled();
    window.removeEventListener(SESSION_EXPIRED_EVENT, listener);
  });
});
