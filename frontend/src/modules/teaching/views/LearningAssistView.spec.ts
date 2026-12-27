import ElementPlus from 'element-plus';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/modules/platform/stores/auth';
import * as teachingApi from '../api/teaching';
import LearningAssistView from './LearningAssistView.vue';

vi.mock('../api/teaching', () => ({
  fetchJobPositions: vi.fn(),
  fetchJobMaterialCatalog: vi.fn(),
  fetchMyJobMaterials: vi.fn(),
  selectJobMaterial: vi.fn(),
  removeJobMaterial: vi.fn(),
  askLearningAssist: vi.fn(),
  fetchLearningAssistRecords: vi.fn(),
}));

const api = vi.mocked(teachingApi);

const selectedMaterial = {
  materialId: '8001',
  materialType: 'COURSE_PROGRESS',
  refId: '4001',
  label: '课程已学：Web 开发',
  createdAt: '2026-12-26T09:00:00+08:00',
};

const qaResult = {
  id: '1',
  serviceType: 'QA',
  positionRef: null,
  positionTitle: null,
  positionSource: null,
  jobRequirement: null,
  selectedMaterials: ['课程已学：Web 开发'],
  resultText: '（模拟）组件通信可用 props 与事件',
  evidenceBasis: '仅使用本次选定材料：课程已学：Web 开发',
  evidenceGaps: '未提供课堂练习记录，相关结论不写成事实',
  simulated: true,
  createdAt: '2026-12-26T10:00:00+08:00',
};

const interviewResult = {
  ...qaResult,
  id: '2',
  serviceType: 'INTERVIEW',
  jobRequirement: 'Java 基础与 SQL',
  resultText: '（模拟）模拟面试提问与建议',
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
  return mount(LearningAssistView, { global: { plugins: [ElementPlus, pinia] } });
}

describe('LearningAssistView 学习与求职辅助', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchJobPositions.mockResolvedValue([] as never);
    api.fetchJobMaterialCatalog.mockResolvedValue([] as never);
    api.fetchMyJobMaterials.mockResolvedValue([selectedMaterial] as never);
    api.fetchLearningAssistRecords.mockResolvedValue([] as never);
  });

  it('没有本人材料时提示补充且不调用辅助服务', async () => {
    api.fetchMyJobMaterials.mockResolvedValue([] as never);
    const wrapper = mountAs('STUDENT');
    await flushPromises();

    await wrapper.find('[data-test="submit-qa"]').trigger('click');
    await flushPromises();

    expect(api.askLearningAssist).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('请先选入至少一项本人材料');
  });

  it('学习答疑只用已选材料并如实标注模拟结果', async () => {
    api.askLearningAssist.mockResolvedValue(qaResult as never);
    api.fetchLearningAssistRecords
      .mockResolvedValueOnce([] as never)
      .mockResolvedValue([qaResult] as never);
    const wrapper = mountAs('STUDENT');
    await flushPromises();

    await wrapper.find('textarea[data-test="qa-question"]').setValue('组件之间如何传递状态？');
    await wrapper.find('[data-test="submit-qa"]').trigger('click');
    await flushPromises();

    expect(api.askLearningAssist).toHaveBeenCalledWith(
      'qa',
      expect.objectContaining({
        materialIds: ['8001'],
        inputText: '组件之间如何传递状态？',
      }),
    );
    const result = wrapper.find('[data-test="assist-result"]');
    expect(result.text()).toContain('组件通信可用 props 与事件');
    expect(result.text()).toContain('仅使用本次选定材料');
    expect(result.text()).toContain('模拟服务结果');
    expect(wrapper.find('[data-test="assist-history"]').text()).toContain('组件通信');
  });

  it('模拟面试缺少岗位与要求时提示，自填要求后可提交', async () => {
    api.askLearningAssist.mockResolvedValue(interviewResult as never);
    const wrapper = mountAs('STUDENT');
    await flushPromises();

    await wrapper.findAll('[data-test="learning-tabs"] button')[1].trigger('click');
    await flushPromises();

    await wrapper.find('[data-test="submit-interview"]').trigger('click');
    await flushPromises();
    expect(api.askLearningAssist).not.toHaveBeenCalled();
    expect(wrapper.text()).toContain('请选择平台岗位或填写岗位要求');

    await wrapper.find('textarea[data-test="interview-requirement"]').setValue('Java 基础与 SQL');
    await wrapper.find('[data-test="submit-interview"]').trigger('click');
    await flushPromises();

    expect(api.askLearningAssist).toHaveBeenCalledWith(
      'interview',
      expect.objectContaining({ materialIds: ['8001'], jobRequirement: 'Java 基础与 SQL' }),
    );
    expect(wrapper.find('[data-test="assist-result"]').text()).toContain('模拟面试提问与建议');
  });

  it('非学生角色只看到限制提示', async () => {
    const wrapper = mountAs('ADMIN');
    await flushPromises();

    expect(wrapper.text()).toContain('本页仅学生可使用');
    expect(wrapper.find('[data-test="submit-qa"]').exists()).toBe(false);
  });
});
