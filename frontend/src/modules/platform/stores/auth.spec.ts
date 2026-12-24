import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { CurrentUser } from '../types';

const authApi = vi.hoisted(() => ({
  fetchCurrentUser: vi.fn(),
  login: vi.fn(),
  logout: vi.fn(),
  switchRole: vi.fn(),
}));

vi.mock('../api/auth', () => authApi);

import { useAuthStore } from './auth';

const admin: CurrentUser = {
  accountId: '1',
  username: 'admin',
  displayName: '平台管理员',
  roles: ['ADMIN'],
  activeRole: 'ADMIN',
  menus: [
    {
      id: '1',
      parentId: null,
      code: 'insight.batch-stats',
      name: '作业批次统计',
      path: '/insight/batch-stats',
      icon: null,
      sortOrder: 10,
    },
  ],
};

describe('platform auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.clearAllMocks();
  });

  it('loads the current user and marks the session as loaded', async () => {
    authApi.fetchCurrentUser.mockResolvedValue(admin);
    const store = useAuthStore();

    await store.loadCurrentUser();

    expect(store.user).toEqual(admin);
    expect(store.loaded).toBe(true);
  });

  it('treats a failed identity request as logged out', async () => {
    authApi.fetchCurrentUser.mockRejectedValue(new Error('401'));
    const store = useAuthStore();

    await store.loadCurrentUser();

    expect(store.user).toBeNull();
    expect(store.loaded).toBe(true);
  });

  it('stores the user returned by login', async () => {
    authApi.login.mockResolvedValue(admin);
    const store = useAuthStore();

    await store.login({ username: 'admin', password: 'Zx@12345' });

    expect(authApi.login).toHaveBeenCalledWith({ username: 'admin', password: 'Zx@12345' });
    expect(store.user).toEqual(admin);
    expect(store.loaded).toBe(true);
  });

  it('replaces the active role and menus after switching role', async () => {
    const switched: CurrentUser = {
      ...admin,
      roles: ['ADMIN', 'TEACHER'],
      activeRole: 'TEACHER',
      menus: [],
    };
    authApi.switchRole.mockResolvedValue(switched);
    const store = useAuthStore();
    store.user = admin;

    await store.switchRole('TEACHER');

    expect(authApi.switchRole).toHaveBeenCalledWith('TEACHER');
    expect(store.user?.activeRole).toBe('TEACHER');
    expect(store.user?.menus).toEqual([]);
  });

  it('clears local identity even when logout request fails', async () => {
    authApi.logout.mockRejectedValue(new Error('network'));
    const store = useAuthStore();
    store.user = admin;

    await store.logout();

    expect(store.user).toBeNull();
    expect(store.loaded).toBe(true);
  });
});
