import { describe, expect, it } from 'vitest';
import { buildNavGroups, roleLabels } from './navGroups';
import type { MenuItem } from '../types';

function menu(code: string, path: string | null, sortOrder: number): MenuItem {
  return { id: String(sortOrder), parentId: null, code, name: code, path, icon: null, sortOrder };
}

const ALL_CODES = [
  'academic.directory',
  'academic.courses',
  'academic.resources',
  'teaching.teacher',
  'teaching.student',
  'teaching.lesson_prep',
  'insight.batch_stats',
  'teaching.questions',
  'insight.teaching_supervision',
  'teaching.growth_resume',
  'platform.videos',
  'teaching.job_assistance',
  'teaching.learning_assist',
  'insight.ai_invocations',
  'insight.ai_skills',
  'insight.ai_workflows',
  'platform.accounts',
  'platform.dictionaries',
  'platform.files',
  'platform.messages',
  'platform.audit_logs',
];

const adminMenus = ALL_CODES.map((code, index) => menu(code, `/${code.replace(/\./g, '/')}`, index + 1));

describe('buildNavGroups', () => {
  it('把管理员授权菜单收进七个一级目录且不落「其他」', () => {
    const groups = buildNavGroups('ADMIN', adminMenus);
    expect(groups.map((group) => group.key)).toEqual([
      'school',
      'planning',
      'archive',
      'supervision',
      'accounts',
      'settings',
      'intelligence',
    ]);
    const codes = groups.flatMap((group) => group.items.map((item) => item.code));
    // 消息与待办由顶栏唯一承载，不再进入一级目录。
    expect(codes.sort()).toEqual([...ALL_CODES].filter((code) => code !== 'platform.messages').sort());
    expect(groups.some((group) => group.key === 'other')).toBe(false);
  });

  it('按目录顺序和菜单 sortOrder 排列二级项', () => {
    const shuffled = [
      menu('teaching.lesson_prep', '/teaching/lesson-prep', 6),
      menu('academic.directory', '/academic/directory', 1),
      menu('teaching.teacher', '/teaching/teacher', 3),
    ];
    const groups = buildNavGroups('TEACHER', shuffled);
    expect(groups[0].key).toBe('teaching');
    expect(groups[0].items.map((item) => item.code)).toEqual([
      'academic.directory',
      'teaching.teacher',
      'teaching.lesson_prep',
    ]);
  });

  it('只展示授权菜单，空目录被丢弃', () => {
    const student = [menu('teaching.student', '/teaching/student', 4), menu('platform.messages', '/platform/messages', 15)];
    const groups = buildNavGroups('STUDENT', student);
    expect(groups.map((group) => group.key)).toEqual(['assignment']);
    expect(groups[0].items.map((item) => item.code)).toEqual(['teaching.student']);
  });

  it('未纳入分组的授权菜单进入「其他」，不丢失', () => {
    const menus = [menu('academic.directory', '/academic/directory', 1), menu('custom.experiment', '/custom', 99)];
    const groups = buildNavGroups('ADMIN', menus);
    const other = groups.find((group) => group.key === 'other');
    expect(other?.items.map((item) => item.code)).toEqual(['custom.experiment']);
  });

  it('跳过分组外的无路径菜单（纯目录菜单不做二级入口）', () => {
    const menus = [menu('academic.directory', '/academic/directory', 1), menu('dir.only', null, 2)];
    const groups = buildNavGroups('ADMIN', menus);
    const codes = groups.flatMap((group) => group.items.map((item) => item.code));
    expect(codes).toEqual(['academic.directory']);
  });

  it('角色标签覆盖三种身份', () => {
    expect(roleLabels.ADMIN).toBe('管理员');
    expect(roleLabels.TEACHER).toBe('教师');
    expect(roleLabels.STUDENT).toBe('学生');
  });
});
