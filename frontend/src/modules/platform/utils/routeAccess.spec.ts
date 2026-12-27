import { describe, expect, it } from 'vitest';
import { isRoleAllowed } from './routeAccess';

describe('routeAccess', () => {
  it('未声明角色的页面登录即可访问', () => {
    expect(isRoleAllowed(undefined, 'STUDENT')).toBe(true);
    expect(isRoleAllowed([], 'STUDENT')).toBe(true);
  });

  it('按当前活动角色限制管理页面', () => {
    expect(isRoleAllowed(['ADMIN'], 'ADMIN')).toBe(true);
    expect(isRoleAllowed(['ADMIN'], 'TEACHER')).toBe(false);
    expect(isRoleAllowed(['ADMIN'], 'STUDENT')).toBe(false);
    expect(isRoleAllowed(['ADMIN', 'TEACHER'], 'TEACHER')).toBe(true);
    expect(isRoleAllowed(['ADMIN', 'TEACHER'], 'STUDENT')).toBe(false);
    expect(isRoleAllowed(['ADMIN', 'STUDENT'], 'STUDENT')).toBe(true);
    expect(isRoleAllowed(['ADMIN'], null)).toBe(false);
  });
});
