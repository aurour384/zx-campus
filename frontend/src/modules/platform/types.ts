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
  activeRole: string | null;
  menus: MenuItem[];
}

export interface AccountView {
  accountId: string;
  username: string;
  displayName: string;
  status: string;
  roles: string[];
}

export interface RoleView {
  roleId: string;
  code: string;
  name: string;
  description: string | null;
  menuIds: string[];
}

export interface ClassScopeView {
  allClasses: boolean;
  classIds: string[];
}

export interface FileObjectView {
  fileId: string;
  fileName: string;
  contentType: string;
  size: number;
  purpose: string;
  versionNo: number;
  classId: string | null;
  uploadedBy: string;
  uploadedAt: string;
  status: string;
}

export interface VideoView {
  videoId: string;
  fileId: string;
  sessionId: string;
  classId: string;
  status: string;
  transcriptStatus: string;
  evaluationStatus: string;
  uploadedBy: string;
  createdAt: string;
}
