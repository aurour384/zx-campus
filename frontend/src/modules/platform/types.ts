export interface LoginPayload {
  username: string;
  password: string;
}

export interface MenuItem {
  id: string;
  parentId: string | null;
  code: string;
  name: string;
  path: string | null;
  icon: string | null;
  sortOrder: number;
}

/** 当前登录身份；menus 是服务端按角色返回的可见菜单。 */
export interface CurrentUser {
  accountId: string;
  username: string;
  displayName: string;
  roles: string[];
  menus: MenuItem[];
}

export interface CsrfTokenResponse {
  token: string;
  headerName: string;
}
