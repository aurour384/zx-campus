import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as api from '../api/aiInvocations';
import type { AiInvocation, AiInvocationDetail } from '../types';
import AiInvocationsView from './AiInvocationsView.vue';

vi.mock('../api/aiInvocations', () => ({
  fetchAiInvocations: vi.fn(),
  fetchAiInvocationDetail: vi.fn(),
  createAiInvocation: vi.fn(),
  retryAiInvocation: vi.fn(),
  confirmAiInvocation: vi.fn(),
  recordLateResult: vi.fn(),
}));

const failedInvocation: AiInvocation = {
  id: '2',
  bizType: 'LESSON_PLAN',
  bizId: 'plan-02',
  capabilityCode: 'LESSON_PLAN_REVIEW',
  capabilityVersion: 'v1.0-fail',
  inputVersion: 'plan-v2',
  initiatorId: 'teacher-01',
  status: 'FAILED',
  resultTarget: 'lessonPlan.reviewResult',
  simulated: true,
  errorCode: 'SAMPLE_CAPABILITY_FAILURE',
  errorMessage: '模拟：能力服务暂时不可用，请稍后重试',
  adoptedAttemptId: null,
  adoptedOutput: null,
  confirmedBy: null,
  confirmedAt: null,
  createdAt: '2026-12-23T14:39:19',
  updatedAt: '2026-12-23T14:39:19',
};

const failedDetail: AiInvocationDetail = {
  invocation: failedInvocation,
  attempts: [
    {
      id: '1',
      attemptNo: 1,
      status: 'FAILED',
      simulated: true,
      output: null,
      errorCode: 'SAMPLE_CAPABILITY_FAILURE',
      errorMessage: '模拟：能力服务暂时不可用，请稍后重试',
      lateResult: false,
      startedAt: '2026-12-23T14:39:19',
      finishedAt: '2026-12-23T14:39:19',
    },
  ],
};

const retriedDetail: AiInvocationDetail = {
  invocation: { ...failedInvocation, status: 'SUCCEEDED', errorCode: null, errorMessage: null },
  attempts: [
    ...failedDetail.attempts,
    {
      id: '2',
      attemptNo: 2,
      status: 'SUCCEEDED',
      simulated: true,
      output: '模拟结果：能力 LESSON_PLAN_REVIEW@v1.0-fail 已处理',
      errorCode: null,
      errorMessage: null,
      lateResult: false,
      startedAt: '2026-12-23T14:40:00',
      finishedAt: '2026-12-23T14:40:00',
    },
  ],
};

const confirmedDetail: AiInvocationDetail = {
  invocation: {
    ...retriedDetail.invocation,
    status: 'MANUAL_HANDLED',
    adoptedAttemptId: '2',
    adoptedOutput: '模拟结果：能力 LESSON_PLAN_REVIEW@v1.0-fail 已处理',
    confirmedBy: 'operator-01',
    confirmedAt: '2026-12-23T14:41:00',
  },
  attempts: retriedDetail.attempts,
};

const lateDetail: AiInvocationDetail = {
  invocation: confirmedDetail.invocation,
  attempts: [
    ...confirmedDetail.attempts,
    {
      id: '3',
      attemptNo: 3,
      status: 'SUCCEEDED',
      simulated: true,
      output: '迟到的模拟结果',
      errorCode: null,
      errorMessage: null,
      lateResult: true,
      startedAt: '2026-12-23T14:42:00',
      finishedAt: '2026-12-23T14:42:00',
    },
  ],
};

function mountView() {
  return mount(AiInvocationsView, {
    global: { plugins: [ElementPlus] },
    attachTo: document.body,
  });
}

describe('AiInvocationsView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(api.fetchAiInvocations).mockResolvedValue([failedInvocation]);
    vi.mocked(api.fetchAiInvocationDetail).mockResolvedValue(failedDetail);
    vi.mocked(api.retryAiInvocation).mockResolvedValue(retriedDetail);
    vi.mocked(api.confirmAiInvocation).mockResolvedValue(confirmedDetail);
    vi.mocked(api.recordLateResult).mockResolvedValue(lateDetail);
  });

  it('加载并展示调用记录，标注模拟来源', async () => {
    const wrapper = mountView();
    await flushPromises();

    expect(api.fetchAiInvocations).toHaveBeenCalledTimes(1);
    expect(wrapper.text()).toContain('AI 调用记录');
    expect(wrapper.text()).not.toContain('当前能力为模拟服务');
    expect(wrapper.text()).toContain('LESSON_PLAN');
    expect(wrapper.text()).toContain('plan-02');
    expect(wrapper.text()).toContain('失败');
    expect(wrapper.text()).toContain('模拟');
    wrapper.unmount();
  });

  it('列表加载失败时展示错误并可重试', async () => {
    vi.mocked(api.fetchAiInvocations).mockRejectedValueOnce(new Error('网络异常'));
    const wrapper = mountView();
    await flushPromises();

    expect(wrapper.text()).toContain('调用记录加载失败：网络异常');
    vi.mocked(api.fetchAiInvocations).mockResolvedValue([failedInvocation]);
    await wrapper.findAll('button').find((btn) => btn.text() === '重试')!.trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('plan-02');
    wrapper.unmount();
  });

  it('查询时按业务类型与状态传给接口', async () => {
    const wrapper = mountView();
    await flushPromises();

    const inputs = wrapper.findAll('.filter-input input');
    await inputs[0].setValue('LESSON_PLAN');
    await wrapper.findAll('button').find((btn) => btn.text() === '查询')!.trigger('click');
    await flushPromises();

    expect(api.fetchAiInvocations).toHaveBeenLastCalledWith({
      bizType: 'LESSON_PLAN',
      bizId: '',
      status: undefined,
    });
    wrapper.unmount();
  });

  it('详情中展示各次尝试并可重试失败调用', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();
    expect(api.fetchAiInvocationDetail).toHaveBeenCalledWith('2');
    expect(document.body.textContent).toContain('各次尝试');

    const retryButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '重试');
    expect(retryButton).toBeTruthy();
    retryButton!.click();
    await flushPromises();

    expect(api.retryAiInvocation).toHaveBeenCalledWith('2');
    expect(document.body.textContent).toContain('模拟结果：能力 LESSON_PLAN_REVIEW@v1.0-fail 已处理');
    wrapper.unmount();
  });

  it('人工确认后登记迟到结果', async () => {
    vi.mocked(api.fetchAiInvocationDetail).mockResolvedValue(retriedDetail);
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();

    const confirmButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '确认');
    expect(confirmButton).toBeTruthy();
    confirmButton!.click();
    await flushPromises();
    expect(api.confirmAiInvocation).toHaveBeenCalledWith('2', { operator: 'operator-01', output: undefined });

    vi.mocked(api.fetchAiInvocationDetail).mockResolvedValue(confirmedDetail);
    wrapper.unmount();
  });

  it('异步任务未完成时自动轮询，到终态后停止并刷新列表', async () => {
    vi.useFakeTimers();
    const pendingInvocation: AiInvocation = {
      ...failedInvocation,
      id: '3',
      bizId: 'plan-async-01',
      status: 'PENDING',
      errorCode: null,
      errorMessage: null,
    };
    const pendingDetail: AiInvocationDetail = {
      invocation: pendingInvocation,
      attempts: [],
      taskId: '9',
    };
    const succeededDetail: AiInvocationDetail = {
      invocation: { ...pendingInvocation, status: 'SUCCEEDED' },
      attempts: retriedDetail.attempts,
      taskId: '9',
    };
    vi.mocked(api.fetchAiInvocations).mockResolvedValue([pendingInvocation]);
    vi.mocked(api.fetchAiInvocationDetail)
      .mockResolvedValueOnce(pendingDetail)
      .mockResolvedValueOnce(succeededDetail);

    const wrapper = mountView();
    await flushPromises();
    expect(wrapper.text()).toContain('待处理');

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();
    expect(api.fetchAiInvocationDetail).toHaveBeenCalledWith('3');
    expect(document.body.textContent).toContain('异步处理中，正在自动刷新');
    expect(document.body.textContent).toContain('异步任务编号');
    expect(document.body.textContent).toContain('9');

    await vi.advanceTimersByTimeAsync(1000);
    await flushPromises();
    expect(api.fetchAiInvocationDetail).toHaveBeenCalledTimes(2);
    expect(document.body.textContent).toContain('已完成');
    expect(api.fetchAiInvocations).toHaveBeenCalledTimes(2);

    // 已到终态，不再继续轮询
    await vi.advanceTimersByTimeAsync(3000);
    await flushPromises();
    expect(api.fetchAiInvocationDetail).toHaveBeenCalledTimes(2);

    wrapper.unmount();
    vi.useRealTimers();
  });
});
