/** 三端身份代码；与后端 activeRole 保持一致。 */
export type RoleCode = 'ADMIN' | 'TEACHER' | 'STUDENT';

/** 主题：宣纸（默认）与夜读。 */
export type ZxTheme = 'paper' | 'night';

const THEME_KEY = 'zx-campus.theme';

export function isRoleCode(value: unknown): value is RoleCode {
  return value === 'ADMIN' || value === 'TEACHER' || value === 'STUDENT';
}

export function readStoredTheme(): ZxTheme {
  if (typeof window === 'undefined') {
    return 'paper';
  }
  return window.localStorage.getItem(THEME_KEY) === 'night' ? 'night' : 'paper';
}

/** 主题挂在 html 上，Element Plus 的浮层也会跟随。 */
export function applyTheme(theme: ZxTheme): void {
  if (typeof document === 'undefined') {
    return;
  }
  document.documentElement.dataset.theme = theme;
  document.documentElement.style.colorScheme = theme === 'night' ? 'dark' : 'light';
}

/** 端色只用于呈现，权限仍由服务端 activeRole 决定。 */
export function applyRole(role: RoleCode | null | undefined): void {
  if (typeof document === 'undefined') {
    return;
  }
  if (isRoleCode(role)) {
    document.documentElement.dataset.role = role;
  } else {
    delete document.documentElement.dataset.role;
  }
}

export function saveTheme(theme: ZxTheme): void {
  if (typeof window !== 'undefined') {
    window.localStorage.setItem(THEME_KEY, theme);
  }
  applyTheme(theme);
}

export function initTheme(): ZxTheme {
  const theme = readStoredTheme();
  applyTheme(theme);
  return theme;
}
