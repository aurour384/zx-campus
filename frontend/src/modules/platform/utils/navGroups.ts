import type { MenuItem } from '../types';

export interface NavGroup {
  key: string;
  label: string;
  codes: string[];
  /** 侧栏收窄时使用的短标签，避免两个「教学」无法区分 */
  short?: string;
}

export interface NavGrouped {
  key: string;
  label: string;
  short: string;
  items: MenuItem[];
}

export const roleLabels: Record<string, string> = {
  STUDENT: '学生',
  TEACHER: '教师',
  ADMIN: '管理员',
};

const FALLBACK_LABEL = '其他';

/**
 * 消息与待办由顶栏唯一承载，不再重复出现在一级目录里；
 * 隐藏只影响发现入口，停用或撤权才阻断使用。
 */
const TOPBAR_CODES = new Set(['platform.messages']);

/**
 * 一级目录 → 二级菜单授权编码。
 * 顺序即导航顺序；不在清单里的菜单会归入「其他」，避免授权菜单被吞掉。
 */
const ROLE_GROUPS: Record<string, NavGroup[]> = {
  STUDENT: [
    { key: 'study', label: '学习', codes: ['teaching.learning_assist', 'platform.videos', 'teaching.questions'] },
    { key: 'assignment', label: '作业', codes: ['teaching.student'] },
    { key: 'growth', label: '成长', codes: ['teaching.growth_resume', 'teaching.job_assistance'] },
  ],
  TEACHER: [
    {
      key: 'teaching',
      label: '教学',
      codes: ['teaching.teacher', 'teaching.lesson_prep', 'academic.directory', 'platform.videos'],
    },
    { key: 'assignment', label: '作业', codes: ['insight.batch_stats'] },
    {
      key: 'follow-up',
      label: '跟进',
      codes: ['teaching.questions', 'insight.teaching_supervision', 'teaching.growth_resume'],
    },
    { key: 'personal', label: '个人', codes: ['platform.files'] },
  ],
  ADMIN: [
    { key: 'school', label: '师生与班级', short: '师生', codes: ['academic.directory'] },
    {
      key: 'planning',
      label: '教学安排',
      short: '安排',
      codes: ['academic.courses', 'academic.schedule', 'academic.resources'],
    },
    {
      key: 'archive',
      label: '教学档案',
      short: '档案',
      codes: [
        'teaching.teacher',
        'teaching.lesson_prep',
        'teaching.student',
        'teaching.questions',
        'teaching.learning_assist',
        'teaching.job_assistance',
        'teaching.growth_resume',
        'insight.batch_stats',
        'platform.videos',
      ],
    },
    { key: 'supervision', label: '监督与改进', short: '监督', codes: ['insight.teaching_supervision'] },
    { key: 'accounts', label: '账号与授权', short: '账号', codes: ['platform.accounts'] },
    {
      key: 'settings',
      label: '设置与留痕',
      short: '设置',
      codes: ['platform.dictionaries', 'platform.files', 'platform.audit_logs'],
    },
    {
      key: 'intelligence',
      label: '智能能力',
      short: '智能',
      codes: ['insight.ai_invocations', 'insight.ai_skills', 'insight.ai_workflows'],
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
    groups.push({ key: def.key, label: def.label, short: def.short ?? def.label.slice(0, 2), items });
  }

  const rest = menus
    .filter((menu) => Boolean(menu.path) && !used.has(menu.code) && !TOPBAR_CODES.has(menu.code))
    .sort((a, b) => a.sortOrder - b.sortOrder);
  if (rest.length > 0) {
    groups.push({ key: 'other', label: FALLBACK_LABEL, short: FALLBACK_LABEL, items: rest });
  }
  return groups;
}

/** 分组落到哪个二级页：学生顶栏点击一级目录时进入第一个可见子页。 */
export function firstPathOf(group: NavGrouped): string | null {
  return group.items[0]?.path ?? null;
}

/** 当前路由属于哪个一级目录；不在任何目录时返回 null。 */
export function activeGroupOf(groups: NavGrouped[], path: string): NavGrouped | null {
  return groups.find((group) => group.items.some((item) => item.path === path)) ?? null;
}
