import { isRoleCode, type RoleCode } from './theme';

export interface RoleDoor {
  code: RoleCode;
  /** 门笺端名 */
  label: string;
  /** 顶栏、侧栏使用的简称 */
  short: string;
  /** 登录地址 */
  path: string;
  /** 门笺功能说明 */
  sub: string;
  /** 门笺构图题名 */
  scene: string;
  /** 登录页左侧题记 */
  tagline: string;
  /** 账号字段标签 */
  accountLabel: string;
  /** 登录按钮文案 */
  action: string;
  /** 门笺插画 key，对应页面内联线稿 */
  art: 'hall' | 'bamboo' | 'water';
  /** 选择页三端并列时的端色：宣纸 / 夜读 */
  accent: string;
  accentNight: string;
  tint: string;
  tintNight: string;
}

export const roleDoors: RoleDoor[] = [
  {
    code: 'ADMIN',
    label: '管理员端',
    short: '管理员',
    path: '/login/admin',
    sub: '教务与平台管理',
    scene: '黛瓦 · 藏书楼',
    tagline: '案牍有序，教有所依。',
    accountLabel: '管理员账号',
    action: '登录管理员端',
    art: 'hall',
    accent: '#344C6B',
    accentNight: '#B6CDEE',
    tint: '#E9EDF4',
    tintNight: '#29394E',
  },
  {
    code: 'TEACHER',
    label: '教师端',
    short: '教师',
    path: '/login/teacher',
    sub: '备课授课与批改',
    scene: '竹窗 · 讲席',
    tagline: '一窗竹影，半卷新知。',
    accountLabel: '教师账号',
    action: '登录教师端',
    art: 'bamboo',
    accent: '#226452',
    accentNight: '#91DDC0',
    tint: '#E5F1E9',
    tintNight: '#203F37',
  },
  {
    code: 'STUDENT',
    label: '学生端',
    short: '学生',
    path: '/login/student',
    sub: '课程作业与成长',
    scene: '水岸 · 书案',
    tagline: '桥那头，又是一页新书。',
    accountLabel: '学生账号',
    action: '登录学生端',
    art: 'water',
    accent: '#216381',
    accentNight: '#9FD9F4',
    tint: '#E4F1F6',
    tintNight: '#203D4C',
  },
];

const roleBySlug: Record<string, RoleCode> = {
  admin: 'ADMIN',
  teacher: 'TEACHER',
  student: 'STUDENT',
};

export function roleFromSlug(slug: string | undefined): RoleCode | null {
  return slug ? (roleBySlug[slug] ?? null) : null;
}

export function doorOf(role: RoleCode): RoleDoor {
  return roleDoors.find((door) => door.code === role) ?? roleDoors[0];
}

/** 未知端名回三端选择页，不静默落到某个端。 */
export function loginPathOf(role: RoleCode): string {
  return doorOf(role).path;
}

const LAST_DOOR_KEY = 'zx-campus.last-door';

/** 记住上次选的端，返回选择页时把焦点还给对应门笺。 */
export function rememberLastDoor(role: RoleCode): void {
  if (typeof window !== 'undefined') {
    window.sessionStorage.setItem(LAST_DOOR_KEY, role);
  }
}

export function readLastDoor(): RoleCode | null {
  if (typeof window === 'undefined') {
    return null;
  }
  const value = window.sessionStorage.getItem(LAST_DOOR_KEY);
  return isRoleCode(value) ? value : null;
}
