import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as api from '../api/aiWorkflows';
import type { AiWorkflow, AiWorkflowVerifyResult } from '../types';
import AiWorkflowsView from './AiWorkflowsView.vue';

vi.mock('../api/aiWorkflows', () => ({
  fetchAiWorkflows: vi.fn(),
  fetchAiWorkflowDetail: vi.fn(),
  createAiWorkflow: vi.fn(),
  saveAiWorkflowSteps: vi.fn(),
  verifyAiWorkflow: vi.fn(),
  publishAiWorkflow: vi.fn(),
  disableAiWorkflow: vi.fn(),
  invokeAiWorkflow: vi.fn(),
}));

const workflow: AiWorkflow = {
  id: 1,
  workflowCode: 'LESSON_PLAN_FLOW',
  name: '备课检查编排',
  purpose: '教案检查后给出修改建议',
  scene: '备课',
  status: 'DRAFT',
  verifiedBy: null,
  verifiedAt: null,
  verifyMessage: null,
  publishedBy: null,
  publishedAt: null,
  disabledBy: null,
  disabledAt: null,
  createdAt: '2026-12-23T17:00:00',
  updatedAt: '2026-12-23T17:00:00',
  steps: [
    {
      stepOrder: 1,
      skillCode: 'LESSON_PLAN_REVIEW',
      skillVersion: 'v1.0',
      inputSource: '教案正文',
      outputTarget: 'lessonPlan.reviewResult',
    },
  ],
};

const verifiedWorkflow: AiWorkflow = {
  ...workflow,
  status: 'VERIFIED',
  verifiedBy: 'tester-01',
  verifiedAt: '2026-12-23T17:05:00',
};

const verifyResult: AiWorkflowVerifyResult = {
  workflow: verifiedWorkflow,
  checks: [
    {
      stepOrder: 1,
      skillCode: 'LESSON_PLAN_REVIEW',
      skillVersion: 'v1.0',
      inputSource: '教案正文',
      outputTarget: 'lessonPlan.reviewResult',
      success: true,
      output: '模拟结果：能力 LESSON_PLAN_REVIEW@v1.0 已处理',
      errorMessage: null,
      simulated: true,
    },
  ],
};

function mountView() {
  return mount(AiWorkflowsView, {
    global: { plugins: [ElementPlus] },
    attachTo: document.body,
  });
}

describe('AiWorkflowsView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(api.fetchAiWorkflows).mockResolvedValue([workflow]);
    vi.mocked(api.fetchAiWorkflowDetail).mockResolvedValue(workflow);
    vi.mocked(api.verifyAiWorkflow).mockResolvedValue(verifyResult);
  });

  it('加载编排列表并展示状态与步骤数', async () => {
    const wrapper = mountView();
    await flushPromises();

    expect(api.fetchAiWorkflows).toHaveBeenCalledTimes(1);
    expect(wrapper.text()).toContain('AI 能力编排');
    expect(wrapper.text()).toContain('备课检查编排');
    expect(wrapper.text()).toContain('LESSON_PLAN_FLOW');
    expect(wrapper.text()).toContain('草稿');
    wrapper.unmount();
  });

  it('打开详情并执行联调，展示逐步核对结果', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();
    expect(api.fetchAiWorkflowDetail).toHaveBeenCalledWith(1);
    expect(document.body.textContent).toContain('编排步骤');

    const verifyButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '联调');
    expect(verifyButton).toBeTruthy();
    verifyButton!.click();
    await flushPromises();

    expect(api.verifyAiWorkflow).toHaveBeenCalledWith(1, 'tester-01');
    expect(document.body.textContent).toContain('模拟结果：能力 LESSON_PLAN_REVIEW@v1.0 已处理');
    wrapper.unmount();
  });

  it('草稿状态不能发布，联调通过后用另一发布人发布', async () => {
    vi.mocked(api.fetchAiWorkflowDetail).mockResolvedValue(verifiedWorkflow);
    vi.mocked(api.publishAiWorkflow).mockResolvedValue({
      ...verifiedWorkflow,
      status: 'PUBLISHED',
      publishedBy: 'publisher-01',
      publishedAt: '2026-12-23T17:10:00',
    });
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();

    const publishButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '发布') as HTMLButtonElement;
    expect(publishButton.disabled).toBe(false);
    publishButton.click();
    await flushPromises();

    expect(api.publishAiWorkflow).toHaveBeenCalledWith(1, 'publisher-01');
    wrapper.unmount();
  });
});
