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

export interface DictionaryTypeView {
  typeId: string;
  code: string;
  name: string;
  status: string;
  sortOrder: number;
}

export interface DictionaryItemView {
  itemId: string;
  typeId: string;
  code: string;
  label: string;
  storageValue: string;
  status: string;
  sortOrder: number;
}

export interface ParameterView {
  parameterId: string;
  key: string;
  value: string;
  valueType: string;
  description: string | null;
  status: string;
  version: number;
  updatedBy: string | null;
  updatedAt: string | null;
}

export interface ParameterHistoryView {
  historyId: string;
  parameterId: string;
  key: string;
  version: number;
  value: string;
  updatedBy: string | null;
  changedAt: string | null;
  changeNote: string | null;
}

export interface MessageView {
  messageId: string;
  recipientAccountId: string;
  eventKey: string;
  title: string;
  content: string | null;
  sourceType: string | null;
  sourceId: string | null;
  actionPath: string | null;
  readAt: string | null;
  completedAt: string | null;
  createdAt: string | null;
}

export interface AuditLogView {
  auditId: string;
  actorAccountId: string | null;
  actorUsername: string | null;
  action: string;
  targetType: string | null;
  targetId: string | null;
  result: string;
  detail: string | null;
  traceId: string | null;
  createdAt: string | null;
}
