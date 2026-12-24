import { defineStore } from 'pinia';
import { ref } from 'vue';
import { fetchCurrentUser, login as loginRequest, logout as logoutRequest, switchRole as switchRoleRequest } from '../api/auth';
import type { CurrentUser, LoginPayload } from '../types';

export const useAuthStore = defineStore('platform-auth', () => {
  const user = ref<CurrentUser | null>(null);
  const loaded = ref(false);

  async function loadCurrentUser(): Promise<CurrentUser | null> {
    try {
      user.value = await fetchCurrentUser();
    } catch {
      user.value = null;
    } finally {
      loaded.value = true;
    }
    return user.value;
  }

  async function login(payload: LoginPayload): Promise<CurrentUser> {
    const current = await loginRequest(payload);
    user.value = current;
    loaded.value = true;
    return current;
  }

  async function logout(): Promise<void> {
    try {
      await logoutRequest();
    } catch {
      // 会话可能已失效；仍然清理本地身份，避免界面停留在旧用户。
    } finally {
      user.value = null;
      loaded.value = true;
    }
  }

  async function switchRole(roleCode: string): Promise<CurrentUser> {
    const current = await switchRoleRequest(roleCode);
    user.value = current;
    loaded.value = true;
    return current;
  }

  function reset(): void {
    user.value = null;
    loaded.value = false;
  }

  return { user, loaded, loadCurrentUser, login, logout, switchRole, reset };
});
