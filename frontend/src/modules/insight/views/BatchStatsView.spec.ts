import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { beforeAll, describe, expect, it, vi } from 'vitest';
import * as api from '../api/batchStats';
import type { BatchStatistics, BatchSummary, StudentPage } from '../types';
import BatchStatsView from './BatchStatsView.vue';

vi.mock('../api/batchStats', () => ({
  fetchBatches: vi.fn(),
  fetchBatchStatistics: vi.fn(),
  fetchBatchStudents: vi.fn(),
  fetchStudentDetail: vi.fn(),
}));

const batches: BatchSummary[] = [
  {
    batchId: 'sample-batch-01',
    batchName: '样例作业批次 · 需求文档与原型',
    className: '01 班',
    courseName: 'Web 全栈实战',
    deadline: '2026-12-26T18:00:00+08:00',
    receivedCount: 20,
    simulated: true,
    dataSource: 'SAMPLE',
  },
];

const statistics: BatchStatistics = {
  batchId: 'sample-batch-01',
  batchName: '样例作业批次 · 需求文档与原型',
  className: '01 班',
  courseName: 'Web 全栈实战',
  deadline: '2026-12-26T18:00:00+08:00',
  simulated: true,
  dataSource: 'SAMPLE',
  receivedCount: 20,
  submissionCount: 18,
  submittedCount: 16,
  resubmissionCount: 2,
  passedCount: 12,
  pendingSubmitCount: 4,
  pendingReviewCount: 3,
  returnedCount: 1,
  submitRate: { numerator: 16, denominator: 20, percent: 80 },
  passRate: { numerator: 12, denominator: 20, percent: 60 },
  firstReview: { averageMinutes: 216, reviewedStudentCount: 14, pendingReviewCount: 3 },
};

const students: StudentPage = {
  total: 3,
  page: 1,
  pageSize: 10,
  items: [
    {
      studentId: 's001',
      studentNo: '20260101',
      studentName: '陈思宁',
      status: 'PENDING_REVIEW',
      latestVersionNo: 2,
      submissionCount: 2,
      firstSubmittedAt: '2026-12-23T14:10:00+08:00',
      lastSubmittedAt: '2026-12-24T09:05:00+08:00',
      firstReviewDecidedAt: '2026-12-23T16:30:00+08:00',
    },
  ],
};

beforeAll(() => {
  class ResizeObserverStub {
    observe(): void {}
    unobserve(): void {}
    disconnect(): void {}
  }
  globalThis.ResizeObserver = globalThis.ResizeObserver ?? (ResizeObserverStub as unknown as typeof ResizeObserver);
});

describe('BatchStatsView', () => {
  it('展示验收样例：18 次提交、提交率 80%、通过率 60%，并标注样例数据', async () => {
    vi.mocked(api.fetchBatches).mockResolvedValue(batches);
    vi.mocked(api.fetchBatchStatistics).mockResolvedValue(statistics);
    vi.mocked(api.fetchBatchStudents).mockResolvedValue(students);

    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    const text = wrapper.text();
    expect(text).toContain('样例数据（模拟）');
    expect(text).toContain('80%');
    expect(text).toContain('60%');
    expect(text).toContain('16 / 20 人');
    expect(text).toContain('12 / 20 人');
    expect(text).toContain('18');
    expect(text).toContain('陈思宁');
    expect(text).toContain('待审核');
    expect(api.fetchBatchStudents).toHaveBeenCalledWith('sample-batch-01', {
      status: undefined,
      keyword: undefined,
      page: 1,
      pageSize: 10,
    });
  });

  it('统计加载失败时可重试', async () => {
    vi.mocked(api.fetchBatches).mockResolvedValue(batches);
    vi.mocked(api.fetchBatchStatistics).mockRejectedValueOnce(new Error('网络异常'));
    vi.mocked(api.fetchBatchStudents).mockResolvedValue(students);

    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    expect(wrapper.text()).toContain('统计加载失败：网络异常');

    vi.mocked(api.fetchBatchStatistics).mockResolvedValue(statistics);
    const retryButton = wrapper.findAll('button').find((button) => button.text() === '重试');
    expect(retryButton).toBeTruthy();
    await retryButton?.trigger('click');
    await flushPromises();

    expect(wrapper.text()).toContain('80%');
  });
});
