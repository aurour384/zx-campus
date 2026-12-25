import ElementPlus from 'element-plus';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/modules/platform/stores/auth';
import * as teachingApi from '../api/teaching';
import JobAssistanceView from './JobAssistanceView.vue';

vi.mock('../api/teaching', () => ({
  fetchJobPositions: vi.fn(),
  createJobPosition: vi.fn(),
  updateJobPosition: vi.fn(),
  fetchJobMaterialCatalog: vi.fn(),
  fetchMyJobMaterials: vi.fn(),
  selectJobMaterial: vi.fn(),
  removeJobMaterial: vi.fn(),
  matchJob: vi.fn(),
  fetchMyJobMatches: vi.fn(),
}));

const api = vi.mocked(teachingApi);

const candidateCourse = {
  materialType: 'COURSE_PROGRESS',
  refId: '4001',
  label: '课程已学：Web 开发',
  detail: '2026-12-25T09:00:00+08:00',
};

const candidateWork = {
  materialType: 'SUBMISSION',
  refId: '9001',
  label: '需求文档作业 · V2',
  detail: 'PASSED · 2026-12-25T10:00:00+08:00',
};

const selectedMaterial = {
  materialId: '8001',
  materialType: 'COURSE_PROGRESS',
  refId: '4001',
  label: '课程已学：Web 开发',
  createdAt: '2026-12-26T09:00:00+08:00',
};

const matchResult = {
  id: 1,
  positionId: null,
  positionTitle: null,
  positionSource: null,
  jobRequirement: 'Java 基础与 SQL',
  materials: ['课程已学：Web 开发'],
  resultText: '（模拟）匹配结果',
  evidenceBasis: '仅使用本次选定材料：课程已学：Web 开发',
  evidenceGaps: '缺少可量化的项目经历',
  simulated: true,
  createdAt: '2026-12-26T10:00:00+08:00',
};

function mountAs(role: string) {
  const pinia = createPinia();
  setActivePinia(pinia);
  const auth = useAuthStore();
  auth.user = {
    accountId: role === 'STUDENT' ? '3001' : '1',
    username: role.toLowerCase(),
    displayName: role === 'STUDENT' ? '陈思宁' : '平台管理员',
    roles: [role],
    activeRole: role,
    menus: [],
  };
  return mount(JobAssistanceView, { global: { plugins: [ElementPlus, pinia] } });
}

describe('JobAssistanceView 求职材料与岗位', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchJobPositions.mockResolvedValue([
      {
        positionId: '5',
        title: 'Java 后端开发实习生',
        source: '校园招聘平台',
        duties: '参与教学平台后端接口开发',
        skillRequirements: 'Java、Spring Boot、MySQL',
        status: 'ENABLED',
        updatedAt: '2026-12-26T08:00:00+08:00',
      },
    ] as never);
    api.fetchJobMaterialCatalog.mockResolvedValue([candidateCourse, candidateWork] as never);
    api.fetchMyJobMaterials.mockResolvedValue([] as never);
    api.fetchMyJobMatches.mockResolvedValue([] as never);
  });

  it('学生从本人履历选入材料并显示在已选清单', async () => {
    api.selectJobMaterial.mockResolvedValue(selectedMaterial as never);
    api.fetchMyJobMaterials
      .mockResolvedValueOnce([] as never)
      .mockResolvedValue([selectedMaterial] as never);

    const wrapper = mountAs('STUDENT');
    await flushPromises();

    expect(wrapper.find('[data-test="material-catalog"]').text()).toContain('课程已学：Web 开发');
    expect(wrapper.find('[data-test="material-catalog"]').text()).toContain('需求文档作业 · V2');

    await wrapper.find('[data-test="select-material"]').trigger('click');
    await flushPromises();

    expect(api.selectJobMaterial).toHaveBeenCalledWith('COURSE_PROGRESS', '4001');
    expect(wrapper.find('[data-test="selected-material"]').text()).toContain('课程已学：Web 开发');
  });

  it('已选材料可以移除', async () => {
    api.fetchMyJobMaterials.mockResolvedValue([selectedMaterial] as never);
    api.removeJobMaterial.mockResolvedValue(undefined as never);

    const wrapper = mountAs('STUDENT');
    await flushPromises();

    await wrapper.find('[data-test="remove-material"]').trigger('click');
    await flushPromises();

    expect(api.removeJobMaterial).toHaveBeenCalledWith('8001');
  });

  it('自填岗位要求发起匹配并展示依据与欠缺证据', async () => {
    api.fetchMyJobMaterials.mockResolvedValue([selectedMaterial] as never);
    api.matchJob.mockResolvedValue(matchResult as never);
    api.fetchMyJobMatches.mockResolvedValue([matchResult] as never);

    const wrapper = mountAs('STUDENT');
    await flushPromises();

    await wrapper.find('textarea[data-test="job-requirement"]').setValue('Java 基础与 SQL');
    await wrapper.find('[data-test="match-job"]').trigger('click');
    await flushPromises();

    expect(api.matchJob).toHaveBeenCalledWith(
      expect.objectContaining({
        jobRequirement: 'Java 基础与 SQL',
        materialIds: ['8001'],
      }),
    );
    const result = wrapper.find('[data-test="match-result"]');
    expect(result.text()).toContain('仅使用本次选定材料');
    expect(result.text()).toContain('缺少可量化的项目经历');
    expect(result.text()).toContain('模拟服务结果');
    expect(wrapper.find('[data-test="match-history"]').text()).toContain('Java 基础与 SQL');
  });

  it('管理员看到岗位列表与维护表单', async () => {
    const wrapper = mountAs('ADMIN');
    await flushPromises();

    expect(wrapper.find('[data-test="position-table"]').text()).toContain('Java 后端开发实习生');
    expect(wrapper.find('[data-test="create-position"]').exists()).toBe(true);
  });
});
