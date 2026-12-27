import type { MenuItem } from '../types';

export interface NavGroup {
  key: string;
  label: string;
  codes: string[];
}

export interface NavGrouped {
  key: string;
  label: string;
  items: MenuItem[];
}

export const roleLabels: Record<string, string> = {
  STUDENT: '学生',
  TEACHER: '教师',
  ADMIN: '管理员',
};

const FALLBACK_LABEL = '其他';

/**
 * 一级目录 → 二级菜单授权编码。
 * 顺序即侧栏顺序；不在清单里的菜单会归入「其他」，避免授权菜单被吞掉。
 */
const ROLE_GROUPS: Record<string, NavGroup[]> = {
  STUDENT: [
    { key: 'study', label: '学习', codes: ['teaching.student', 'teaching.learning_assist', 'platform.videos'] },
    { key: 'interaction', label: '互动', codes: ['teaching.questions', 'teaching.job_assistance'] },
    { key: 'personal', label: '个人', codes: ['teaching.growth_resume', 'platform.messages'] },
  ],
  TEACHER: [
    { key: 'teaching', label: '教学', codes: ['teaching.teacher', 'academic.directory', 'teaching.lesson_prep'] },
    { key: 'assignment', label: '作业', codes: ['insight.batch_stats'] },
    {
      key: 'follow-up',
      label: '跟进',
      codes: ['teaching.questions', 'insight.teaching_supervision', 'teaching.growth_resume', 'platform.videos'],
    },
    { key: 'personal', label: '个人', codes: ['platform.files', 'platform.messages'] },
  ],
  ADMIN: [
    { key: 'school', label: '师生与班级', codes: ['academic.directory'] },
    { key: 'planning', label: '教学安排', codes: ['academic.schedule', 'academic.courses', 'academic.resources'] },
    {
      key: 'archive',
      label: '教学档案',
      codes: [
        'teaching.teacher',
        'teaching.lesson_prep',
        'teaching.questions',
        'teaching.student',
        'teaching.learning_assist',
        'teaching.job_assistance',
        'teaching.growth_resume',
        'insight.batch_stats',
        'platform.videos',
      ],
    },
    { key: 'supervision', label: '监督与改进', codes: ['insight.teaching_supervision'] },
    {
      key: 'intelligence',
      label: '智能能力',
      codes: ['insight.ai_invocations', 'insight.ai_skills', 'insight.ai_workflows'],
    },
    {
      key: 'platform',
      label: '平台设置',
      codes: ['platform.accounts', 'platform.dictionaries', 'platform.files', 'platform.messages', 'platform.audit_logs'],
    },
  ],
};

export function buildNavGroups(role: string | null | undefined, menus: MenuItem[]): NavGrouped[] {
  const byCode = new Map<string, MenuItem>();
  for (const menu of menus) {
    if (menu.path) {
      byCode.set(menu.code, menu);
    }
  }

  const groups: NavGrouped[] = [];
  const used = new Set<string>();
  for (const def of ROLE_GROUPS[role ?? ''] ?? []) {
    const items = def.codes
      .map((code) => byCode.get(code))
      .filter((item): item is MenuItem => Boolean(item));
    if (items.length === 0) {
      continue;
    }
    items.sort((a, b) => a.sortOrder - b.sortOrder);
    items.forEach((item) => used.add(item.code));
    groups.push({ key: def.key, label: def.label, items });
  }

  const rest = menus
    .filter((menu) => Boolean(menu.path) && !used.has(menu.code))
    .sort((a, b) => a.sortOrder - b.sortOrder);
  if (rest.length > 0) {
    groups.push({ key: 'other', label: FALLBACK_LABEL, items: rest });
  }
  return groups;
}
