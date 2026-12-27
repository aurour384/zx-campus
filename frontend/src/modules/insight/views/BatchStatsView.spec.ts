import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus, { ElSelect } from 'element-plus';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as api from '../api/batchStats';
import type { BatchStatistics, BatchSummary, ImprovementPage, StudentPage } from '../types';
import BatchStatsView from './BatchStatsView.vue';

vi.mock('../api/batchStats', () => ({
  fetchBatches: vi.fn(),
  fetchBatchStatistics: vi.fn(),
  fetchBatchStudents: vi.fn(),
  fetchStudentDetail: vi.fn(),
  fetchImprovementTodos: vi.fn(),
}));

const batches: BatchSummary[] = [
  {
    batchId: '6500',
    batchName: '统计口径样例批次',
    className: '知行课堂-2026春-软件2班',
    courseName: 'Web 全栈实战',
    deadline: '2026-12-22T23:59:59+08:00',
    receivedCount: 20,
    simulated: true,
    dataSource: 'SAMPLE',
  },
];

const statistics: BatchStatistics = {
  batchId: '6500',
  batchName: '统计口径样例批次',
  className: '知行课堂-2026春-软件2班',
  courseName: 'Web 全栈实战',
  deadline: '2026-12-22T23:59:59+08:00',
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
  firstReview: { averageMinutes: 432, reviewedStudentCount: 14, pendingReviewCount: 3 },
};

const students: StudentPage = {
  total: 3,
  page: 1,
  pageSize: 10,
  items: [
    {
      studentId: '3113',
      studentNo: 'S3113',
      studentName: '许一鸣',
      status: 'PENDING_REVIEW',
      latestVersionNo: 2,
      submissionCount: 2,
      firstSubmittedAt: '2026-12-21T12:00:00+08:00',
      lastSubmittedAt: '2026-12-22T15:00:00+08:00',
      firstReviewDecidedAt: '2026-12-22T09:00:00+08:00',
    },
  ],
};

const improvements: ImprovementPage = {
  total: 2,
  page: 1,
  pageSize: 10,
  counts: { open: 2, pendingEvidence: 1, pendingClose: 1 },
  options: {
    classes: [
      { id: '1001', label: '软件1班' },
      { id: '1002', label: '软件2班' },
    ],
    courses: [
      { id: '4001', label: 'Web 全栈 A' },
      { id: '4002', label: 'Web 全栈 B' },
    ],
    batches: [{ id: '9001', label: '软件1班 · 第一次作业' }],
  },
  items: [
    {
      id: 11,
      title: '备课提问环节不足',
      description: '课堂提问较少',
      teacherId: '2001',
      teacherName: '张老师',
      scopeType: 'CLASS',
      scopeRef: '1001',
      scopeLabel: '班级 · 软件1班',
      recordType: 'LESSON_PREP',
      recordRef: 'BP-20261225-001',
      requirement: '补充课堂提问环节的设计说明',
      status: 'ASSIGNED',
      progress: 'PENDING_EVIDENCE',
      followUpReason: null,
      classIds: ['1001'],
      classNames: ['软件1班'],
      courseVersionIds: ['4001'],
      courseNames: ['Web 全栈 A'],
      createdAt: '2026-12-25T09:00:00',
      updatedAt: '2026-12-25T09:00:00',
    },
    {
      id: 12,
      title: '课件未更新到新版',
      description: null,
      teacherId: '2002',
      teacherName: '李老师',
      scopeType: 'TEACHING_SESSION',
      scopeRef: '7001',
      scopeLabel: '排课场次 · 软件1班 2026-12-24',
      recordType: 'LESSON_MATERIAL',
      recordRef: 'LM-20261224-002',
      requirement: '按新版目录更新课件',
      status: 'EVIDENCE_SUBMITTED',
      progress: 'PENDING_CLOSE',
      followUpReason: null,
      classIds: ['1001'],
      classNames: ['软件1班'],
      courseVersionIds: ['4001'],
      courseNames: ['Web 全栈 A'],
      createdAt: '2026-12-24T09:00:00',
      updatedAt: '2026-12-25T10:00:00',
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

beforeEach(() => {
  vi.clearAllMocks();
  vi.mocked(api.fetchBatches).mockResolvedValue(batches);
  vi.mocked(api.fetchBatchStatistics).mockResolvedValue(statistics);
  vi.mocked(api.fetchBatchStudents).mockResolvedValue(students);
  vi.mocked(api.fetchImprovementTodos).mockResolvedValue(improvements);
});

describe('BatchStatsView', () => {
  it('展示验收样例：18 次提交、提交率 80%、通过率 60%，页面不显示内部模拟标签', async () => {
    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    const text = wrapper.text();
    expect(text).not.toContain('样例数据（模拟）');
    expect(text).toContain('80%');
    expect(text).toContain('60%');
    expect(text).toContain('16 / 20 人');
    expect(text).toContain('12 / 20 人');
    expect(text).toContain('18');
    expect(text).toContain('许一鸣');
    expect(text).toContain('待审核');
    expect(api.fetchBatchStudents).toHaveBeenCalledWith('6500', {
      status: undefined,
      keyword: undefined,
      page: 1,
      pageSize: 10,
    });
  });

  it('统计加载失败时可重试', async () => {
    vi.mocked(api.fetchBatchStatistics).mockRejectedValueOnce(new Error('网络异常'));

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

  it('管理待办单列改进：未办结改进计数、补交单列不重复计入', async () => {
    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    expect(api.fetchImprovementTodos).toHaveBeenCalledWith({
      classId: undefined,
      courseVersionId: undefined,
      batchId: undefined,
      page: 1,
      pageSize: 10,
    });
    const todo = wrapper.find('.todo-row');
    expect(todo.text()).toContain('管理待办');
    expect(todo.text()).toContain('待批');
    expect(todo.text()).toContain('补交');
    expect(todo.text()).toContain('单列，不计入改进');
    expect(todo.text()).toContain('改进');
    // 补交 2 次来自批次统计；改进口径计数 2 项来自丙02 未办结任务，两者互不混算
    expect(todo.text()).toContain('2次');
    expect(todo.text()).toContain('2项');
  });

  it('展示改进待办名单：负责人、进度，并可查看任务详情', async () => {
    const wrapper = mount(BatchStatsView, {
      global: { plugins: [ElementPlus] },
      attachTo: document.body,
    });
    await flushPromises();

    const panel = wrapper.find('.improvement-panel');
    expect(panel.text()).toContain('管理待办 · 改进');
    expect(panel.text()).toContain('未办结 2 项');
    expect(panel.text()).toContain('待老师提交落实说明 1');
    expect(panel.text()).toContain('已提交待管理者办结 1');
    expect(panel.text()).toContain('备课提问环节不足');
    expect(panel.text()).toContain('张老师');
    expect(panel.text()).toContain('待老师提交落实说明');
    expect(panel.text()).toContain('已提交落实说明，待管理者办结');
    expect(panel.text()).toContain('班级 · 软件1班');

    const viewButton = panel.findAll('button').find((button) => button.text() === '查看');
    expect(viewButton).toBeTruthy();
    await viewButton?.trigger('click');
    await flushPromises();

    expect(document.body.textContent).toContain('补充课堂提问环节的设计说明');
    expect(document.body.textContent).toContain('BP-20261225-001');
    expect(document.body.textContent).toContain('A16 只查看负责人与进度，不代办结');
    wrapper.unmount();
  });

  it('改进待办可按班级筛选并重新请求名单', async () => {
    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    const classSelect = wrapper
      .findAllComponents(ElSelect)
      .find((select) => select.classes().includes('improvement-select'));
    expect(classSelect).toBeTruthy();
    await classSelect?.vm.$emit('update:modelValue', '1001');
    await classSelect?.vm.$emit('change', '1001');
    await flushPromises();

    expect(api.fetchImprovementTodos).toHaveBeenLastCalledWith({
      classId: '1001',
      courseVersionId: undefined,
      batchId: undefined,
      page: 1,
      pageSize: 10,
    });
  });

  it('改进待办加载失败时可重试', async () => {
    vi.mocked(api.fetchImprovementTodos).mockRejectedValueOnce(new Error('网络异常'));

    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    expect(wrapper.text()).toContain('改进待办加载失败：网络异常');

    const panel = wrapper.find('.improvement-panel');
    const retryButton = panel.findAll('button').find((button) => button.text() === '重试');
    await retryButton?.trigger('click');
    await flushPromises();

    expect(wrapper.find('.improvement-panel').text()).toContain('备课提问环节不足');
  });

  it('批次统计被拒（管理员读真实批次 403）时改进待办仍独立可见并提示降级', async () => {
    vi.mocked(api.fetchBatches).mockRejectedValueOnce(new Error('仅教师可执行该操作'));

    const wrapper = mount(BatchStatsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    expect(wrapper.text()).toContain('批次加载失败：仅教师可执行该操作');
    const todo = wrapper.find('.todo-row');
    expect(todo.text()).toContain('管理待办');
    expect(todo.text()).toContain('改进');
    expect(todo.text()).toContain('2项');
    // 无批次统计时不渲染待批/补交卡片，只保留独立的改进待办
    expect(todo.text()).not.toContain('待批');
    expect(todo.text()).not.toContain('补交');
    const hint = wrapper.find('.improvement-degrade-hint');
    expect(hint.exists()).toBe(true);
    expect(hint.text()).toContain('仅教师可执行该操作');
    expect(wrapper.find('.improvement-panel').text()).toContain('备课提问环节不足');
  });
});
