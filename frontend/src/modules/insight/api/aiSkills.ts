import { http } from '@/api/http';
import type { AiSkill, AiSkillVersion, CreateAiSkillPayload } from '../types';

export async function fetchAiSkills(): Promise<AiSkill[]> {
  const { data } = await http.get<AiSkill[]>('/insight/ai-skills');
  return data;
}

export async function fetchAiSkillDetail(skillId: number): Promise<AiSkill> {
  const { data } = await http.get<AiSkill>(`/insight/ai-skills/${skillId}`);
  return data;
}

export async function createAiSkill(payload: CreateAiSkillPayload): Promise<AiSkill> {
  const { data } = await http.post<AiSkill>('/insight/ai-skills', payload);
  return data;
}

export async function createAiSkillVersion(
  skillId: number,
  payload: { version: string; configText?: string },
): Promise<AiSkill> {
  const { data } = await http.post<AiSkill>(`/insight/ai-skills/${skillId}/versions`, payload);
  return data;
}

export async function testAiSkillVersion(
  skillId: number,
  version: string,
  operator: string,
): Promise<AiSkillVersion> {
  const { data } = await http.post<AiSkillVersion>(
    `/insight/ai-skills/${skillId}/versions/${encodeURIComponent(version)}/test`,
    { operator },
  );
  return data;
}
