import { http } from '@/api/http';
import type { AuditLogView } from '../types';

export interface AuditLogFilters {
  action?: string;
  result?: string;
  targetType?: string;
  targetId?: string;
  limit?: number;
}

export async function fetchAuditLogs(filters: AuditLogFilters = {}): Promise<AuditLogView[]> {
  const { data } = await http.get<AuditLogView[]>('/platform/audit-logs', { params: filters });
  return data;
}
