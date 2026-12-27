/** 路由级角色校验：未声明 roles 的页面登录即可访问；声明后只允许当前活动角色在列表内访问。 */
export function isRoleAllowed(allowedRoles: unknown, activeRole: string | null | undefined): boolean {
  if (!Array.isArray(allowedRoles) || allowedRoles.length === 0) {
    return true;
  }
  return Boolean(activeRole) && (allowedRoles as string[]).includes(activeRole as string);
}
