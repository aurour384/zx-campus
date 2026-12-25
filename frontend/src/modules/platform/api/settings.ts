import { http } from '@/api/http';
import { ensureCsrfCookie } from './auth';
import type {
  DictionaryItemView,
  DictionaryTypeView,
  ParameterHistoryView,
  ParameterView,
} from '../types';

export async function fetchDictionaryTypes(): Promise<DictionaryTypeView[]> {
  const { data } = await http.get<DictionaryTypeView[]>('/platform/dictionary-types');
  return data;
}

export async function createDictionaryType(payload: {
  code: string;
  name: string;
  sortOrder?: number;
}): Promise<DictionaryTypeView> {
  await ensureCsrfCookie();
  const { data } = await http.post<DictionaryTypeView>('/platform/dictionary-types', payload);
  return data;
}

export async function updateDictionaryType(
  typeId: string,
  payload: { name: string; status: string; sortOrder?: number },
): Promise<DictionaryTypeView> {
  await ensureCsrfCookie();
  const { data } = await http.put<DictionaryTypeView>(`/platform/dictionary-types/${typeId}`, payload);
  return data;
}

export async function fetchDictionaryItems(
  typeId: string,
  activeOnly = false,
): Promise<DictionaryItemView[]> {
  const { data } = await http.get<DictionaryItemView[]>(
    `/platform/dictionary-types/${typeId}/items`,
    { params: { activeOnly } },
  );
  return data;
}

export async function createDictionaryItem(
  typeId: string,
  payload: { code: string; label: string; storageValue: string; sortOrder?: number },
): Promise<DictionaryItemView> {
  await ensureCsrfCookie();
  const { data } = await http.post<DictionaryItemView>(
    `/platform/dictionary-types/${typeId}/items`,
    payload,
  );
  return data;
}

export async function updateDictionaryItem(
  itemId: string,
  payload: { label: string; status: string; sortOrder?: number },
): Promise<DictionaryItemView> {
  await ensureCsrfCookie();
  const { data } = await http.put<DictionaryItemView>(`/platform/dictionary-items/${itemId}`, payload);
  return data;
}

export async function fetchParameters(): Promise<ParameterView[]> {
  const { data } = await http.get<ParameterView[]>('/platform/parameters');
  return data;
}

export async function updateParameter(
  key: string,
  payload: { value: string; expectedVersion: number; note?: string },
): Promise<ParameterView> {
  await ensureCsrfCookie();
  const { data } = await http.put<ParameterView>(`/platform/parameters/${key}`, payload);
  return data;
}

export async function restoreParameter(
  key: string,
  payload: { historyVersion: number; expectedVersion: number; note?: string },
): Promise<ParameterView> {
  await ensureCsrfCookie();
  const { data } = await http.post<ParameterView>(`/platform/parameters/${key}/restore`, payload);
  return data;
}

export async function fetchParameterHistory(key: string): Promise<ParameterHistoryView[]> {
  const { data } = await http.get<ParameterHistoryView[]>(`/platform/parameters/${key}/history`);
  return data;
}
