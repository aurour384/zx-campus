import { describe, expect, it } from 'vitest';
import { filterAccessibleMenus } from './menuSearch';
import type { MenuItem } from '../types';

const menus: MenuItem[] = [
  { id: '1', parentId: null, code: 'teaching.teacher', name: '授课与作业', path: '/teaching/teacher', icon: null, sortOrder: 4 },
  { id: '2', parentId: null, code: 'platform.files', name: '文件管理', path: '/platform/files', icon: null, sortOrder: 11 },
  { id: '3', parentId: null, code: 'platform.tools', name: '目录维护', path: null, icon: null, sortOrder: 99 },
];

describe('filterAccessibleMenus', () => {
  it('matches only menus in the provided accessible list', () => {
    expect(filterAccessibleMenus(menus, '作业').map((menu) => menu.code)).toEqual(['teaching.teacher']);
    expect(filterAccessibleMenus(menus, '课程')).toEqual([]);
  });

  it('searches name, path and code with multiple terms', () => {
    expect(filterAccessibleMenus(menus, 'platform files').map((menu) => menu.code)).toEqual(['platform.files']);
    expect(filterAccessibleMenus(menus, '/teaching').map((menu) => menu.code)).toEqual(['teaching.teacher']);
  });

  it('never returns parent-only nodes without a route', () => {
    expect(filterAccessibleMenus(menus, '目录')).toEqual([]);
  });
});
