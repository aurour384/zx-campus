/**
 * 只接受站内绝对路径；排除 // 与 /\ 形式的协议相对地址，避免登录后被带到外站。
 */
export function resolveRedirectTarget(value: unknown): string {
  if (typeof value !== 'string') {
    return '/';
  }
  if (!value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\')) {
    return '/';
  }
  return value;
}
