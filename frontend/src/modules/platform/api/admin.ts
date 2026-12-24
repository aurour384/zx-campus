import { http } from '@/api/http';
import { ensureCsrfCookie } from './auth';
import type { AccountView, ClassScopeView, MenuItem, RoleView } from '../types';

export async function fetchAccounts(): Promise<AccountView[]> {
  const { data } = await http.get<AccountView[]>('/platform/accounts');
  return data;
}

export async function fetchRoles(): Promise<RoleView[]> {
  const { data } = await http.get<RoleView[]>('/platform/roles');
  return data;
}

export async function fetchMenus(): Promise<MenuItem[]> {
  const { data } = await http.get<MenuItem[]>('/platform/menus');
  return data;
}

export async function fetchClassScope(): Promise<ClassScopeView> {
  const { data } = await http.get<ClassScopeView>('/platform/scope/classes');
  return data;
}

export async function updateAccountRoles(accountId: string, roleCodes: string[]): Promise<AccountView> {
  await ensureCsrfCookie();
  const { data } = await http.put<AccountView>(`/platform/accounts/${accountId}/roles`, { roleCodes });
  return data;
}

export async function updateRoleMenus(roleCode: string, menuIds: string[]): Promise<RoleView> {
  await ensureCsrfCookie();
  const { data } = await http.put<RoleView>(`/platform/roles/${roleCode}/menus`, { menuIds });
  return data;
}
