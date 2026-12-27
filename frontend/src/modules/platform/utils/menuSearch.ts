import type { MenuItem } from '../types';

/** 仅从当前身份已经拿到的菜单中筛选，不能使用全局菜单表。 */
export function filterAccessibleMenus(menus: MenuItem[], query: string): MenuItem[] {
  const terms = query.trim().toLowerCase().split(/\s+/).filter(Boolean);
  if (terms.length === 0) {
    return menus.filter((menu) => menu.path !== null);
  }
  return menus.filter((menu) => {
    if (menu.path === null) {
      return false;
    }
    const haystack = `${menu.name} ${menu.path} ${menu.code}`.toLowerCase();
    return terms.every((term) => haystack.includes(term));
  });
}
