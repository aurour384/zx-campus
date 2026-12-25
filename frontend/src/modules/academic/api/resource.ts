import { http } from '@/api/http';
import type { ProjectResourceView, ResourceDeliveryView, ResourceVersionView } from '../types';

export async function fetchResources(): Promise<ProjectResourceView[]> {
  const { data } = await http.get<ProjectResourceView[]>('/academic/resources');
  return data;
}

export async function createResource(request: {
  resourceCode: string;
  name: string;
  repoUrl?: string;
}): Promise<ProjectResourceView> {
  const { data } = await http.post<ProjectResourceView>('/academic/resources', request);
  return data;
}

export async function fetchResourceVersions(resourceId: string): Promise<ResourceVersionView[]> {
  const { data } = await http.get<ResourceVersionView[]>(
    `/academic/resources/${encodeURIComponent(resourceId)}/versions`,
  );
  return data;
}

export async function addResourceVersion(
  resourceId: string,
  request: { checklist: string; fileRefIds?: string },
): Promise<ResourceVersionView> {
  const { data } = await http.post<ResourceVersionView>(
    `/academic/resources/${encodeURIComponent(resourceId)}/versions`,
    request,
  );
  return data;
}

export async function deliverResource(request: {
  resourceVersionId: string;
  classId: string;
  teacherId: string;
  courseVersionId?: string;
  outlineItemId?: string;
}): Promise<ResourceDeliveryView> {
  const { data } = await http.post<ResourceDeliveryView>('/academic/resources/deliveries', request);
  return data;
}

export async function fetchDeliveries(): Promise<ResourceDeliveryView[]> {
  const { data } = await http.get<ResourceDeliveryView[]>('/academic/resources/deliveries');
  return data;
}
