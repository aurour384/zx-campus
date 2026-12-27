import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as api from '../api/aiSkills';
import type { AiSkill } from '../types';
import AiSkillsView from './AiSkillsView.vue';

vi.mock('../api/aiSkills', () => ({
  fetchAiSkills: vi.fn(),
  fetchAiSkillDetail: vi.fn(),
  createAiSkill: vi.fn(),
  createAiSkillVersion: vi.fn(),
  testAiSkillVersion: vi.fn(),
}));

const skill: AiSkill = {
  id: 1,
  agentCode: 'ACHIEVEMENT_AGENT',
  agentName: '教学辅助智能体',
  skillCode: 'LESSON_PLAN_REVIEW',
  name: '教案检查',
  purpose: '检查教案是否符合教学要求',
  allowedMaterials: '教案正文、课程目录',
  returnTarget: 'lessonPlan.reviewResult',
  publishedVersion: null,
  latestVersion: 'v1.0',
  latestStatus: 'TEST_FAILED',
  versions: [],
};

const skillDetail: AiSkill = {
  ...skill,
  versions: [
    {
      id: 1,
      version: 'v1.0',
      status: 'TEST_FAILED',
      configText: '草稿配置',
      testOutput: null,
      testFailureReason: 'SAMPLE_CAPABILITY_FAILURE：模拟：能力服务暂时不可用',
      testedBy: 'tester-01',
      testedAt: '2026-12-23T16:00:00',
      simulated: true,
      createdAt: '2026-12-23T15:00:00',
      updatedAt: '2026-12-23T16:00:00',
    },
  ],
};

function mountView() {
  return mount(AiSkillsView, {
    global: { plugins: [ElementPlus] },
    attachTo: document.body,
  });
}

describe('AiSkillsView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(api.fetchAiSkills).mockResolvedValue([skill]);
    vi.mocked(api.fetchAiSkillDetail).mockResolvedValue(skillDetail);
    vi.mocked(api.testAiSkillVersion).mockResolvedValue({
      ...skillDetail.versions[0],
      status: 'TEST_PASSED',
      testOutput: '模拟结果：单项测试通过',
      testFailureReason: null,
    });
  });

  it('加载技能目录并标注模拟服务与发布状态', async () => {
    const wrapper = mountView();
    await flushPromises();

    expect(api.fetchAiSkills).toHaveBeenCalledTimes(1);
    expect(wrapper.text()).toContain('智能体与技能目录');
    expect(wrapper.text()).not.toContain('能力执行为模拟服务');
    expect(wrapper.text()).toContain('教案检查');
    expect(wrapper.text()).toContain('LESSON_PLAN_REVIEW');
    expect(wrapper.text()).toContain('未发布');
    expect(wrapper.text()).toContain('测试失败');
    wrapper.unmount();
  });

  it('列表加载失败时可重试', async () => {
    vi.mocked(api.fetchAiSkills).mockRejectedValueOnce(new Error('网络异常'));
    const wrapper = mountView();
    await flushPromises();
    expect(wrapper.text()).toContain('技能目录加载失败：网络异常');

    await wrapper.findAll('button').find((btn) => btn.text() === '重试')!.trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('教案检查');
    wrapper.unmount();
  });

  it('打开版本抽屉并执行单项测试', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '版本')!.trigger('click');
    await flushPromises();
    expect(api.fetchAiSkillDetail).toHaveBeenCalledWith(1);
    expect(document.body.textContent).toContain('版本与单项测试');
    expect(document.body.textContent).toContain('SAMPLE_CAPABILITY_FAILURE');

    const testButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '单项测试');
    expect(testButton).toBeTruthy();
    testButton!.click();
    await flushPromises();

    expect(api.testAiSkillVersion).toHaveBeenCalledWith(1, 'v1.0', 'tester-01');
    wrapper.unmount();
  });

  it('新增技能校验必填', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '新增技能')!.trigger('click');
    await flushPromises();
    const saveButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '保存');
    saveButton!.click();
    await flushPromises();
    expect(api.createAiSkill).not.toHaveBeenCalled();
    expect(document.body.textContent).toContain('不能为空');
    wrapper.unmount();
  });
});
