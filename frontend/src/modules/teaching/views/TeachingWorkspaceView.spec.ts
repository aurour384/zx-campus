import ElementPlus from 'element-plus';
import { flushPromises, mount } from '@vue/test-utils';
import { createMemoryHistory, createRouter } from 'vue-router';
import { beforeAll, beforeEach, describe, expect, it, vi } from 'vitest';
import * as directoryApi from '@/modules/academic/api/directory';
import * as teachingApi from '../api/teaching';
import TeachingWorkspaceView from './TeachingWorkspaceView.vue';

vi.mock('../api/teaching', () => ({
  confirmLearned: vi.fn(),
  confirmSessionStudent: vi.fn(),
  correctSessionRecord: vi.fn(),
  createBatch: vi.fn(),
  fetchBatch: vi.fn(),
  fetchBatches: vi.fn(),
  fetchPendingSubmissions: vi.fn(),
  fetchSessionRecords: vi.fn(),
  fetchSessionStudents: vi.fn(),
  fetchStudentProgress: vi.fn(),
  fetchSubmissionDetail: vi.fn(),
  patchBatch: vi.fn(),
  publishBatch: vi.fn(),
  recordSession: vi.fn(),
  reviewSubmission: vi.fn(),
}));

vi.mock('@/modules/academic/api/directory', () => ({
  fetchClasses: vi.fn(),
  fetchRoster: vi.fn(),
}));

const api = vi.mocked(teachingApi);

/** 作业发布、待审队列与审核详情由 URL view 参数驱动，测试需要真实 router 才能切换子视图。 */
async function mountView() {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [{ path: '/', component: { template: '<div />' } }],
  });
  const wrapper = mount(TeachingWorkspaceView, { global: { plugins: [ElementPlus, router] } });
  await flushPromises();
  await router.isReady();
  return { wrapper, router };
}

const batchSummary = {
  batchId: '100',
  batchNo: 'AB-20261225-001',
  classId: '1001',
  title: '首次作业',
  scopeType: 'WHOLE_CLASS',
  status: 'PUBLISHED',
  dueAt: '2026-12-28T23:59:00+08:00',
  publishedAt: '2026-12-25T01:00:00+08:00',
  receiverCount: 2,
  pendingCount: 1,
};

const pendingRow = {
  submissionId: '9001',
  studentId: '3001',
  studentName: '陈思宁',
  versionNo: 1,
  status: 'SUBMITTED',
  submittedAt: '2026-12-25T02:00:00+08:00',
  firstSubmission: true,
};

const review = {
  reviewId: '7001',
  submissionId: '9001',
  studentId: '3001',
  versionNo: 1,
  decision: 'RETURNED',
  comment: '分支里没有需求文档',
  requiredFix: '补需求文档后重新提交',
  roundNo: 1,
  reviewedAt: '2026-12-25T03:00:00+08:00',
  reviewerId: '2001',
  reviewerName: '王老师',
  supersededByReviewId: null,
  supersededAt: null,
  submissionStatus: 'RETURNED',
};

const detail = {
  submissionId: '9001',
  batchId: '100',
  studentId: '3001',
  studentName: '陈思宁',
  classId: '1001',
  versionNo: 1,
  status: 'SUBMITTED',
  submittedAt: '2026-12-25T02:00:00+08:00',
  summary: '首次提交',
  repoUrl: 'https://github.com/aurour384/zx-campus',
  branchUrl: 'https://github.com/aurour384/zx-campus/tree/feat/student-3001',
  snapshotSaved: false,
  snapshotNote: '仅记录分支地址，未留存当时的代码快照',
  latestVersion: true,
  resubmittable: false,
  items: [
    {
      batchItemId: '10',
      itemCode: 'REQ_DOC',
      itemName: '需求文档',
      itemType: 'TEXT',
      textContent: '需求文档正文',
      fileId: null,
      externalUrl: null,
      missing: false,
    },
  ],
  versions: [
    {
      submissionId: '9001',
      versionNo: 1,
      previousSubmissionId: null,
      status: 'SUBMITTED',
      submittedAt: '2026-12-25T02:00:00+08:00',
      reviews: [],
    },
  ],
  latestReview: null,
};

describe('TeachingWorkspaceView 审核', () => {
  beforeAll(() => {
    class ResizeObserverStub {
      observe(): void {}
      unobserve(): void {}
      disconnect(): void {}
    }
    globalThis.ResizeObserver =
      globalThis.ResizeObserver ?? (ResizeObserverStub as unknown as typeof ResizeObserver);
  });

  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(directoryApi.fetchClasses).mockResolvedValue([{ classId: '1001', name: '软件1班' }] as never);
    vi.mocked(directoryApi.fetchRoster).mockResolvedValue({ students: [] } as never);
    api.fetchBatches.mockResolvedValue([batchSummary]);
    api.fetchBatch.mockResolvedValue({ ...batchSummary, version: 1, items: [], receivers: [] } as never);
    api.fetchPendingSubmissions.mockResolvedValue([pendingRow]);
    api.fetchSubmissionDetail.mockResolvedValue(detail as never);
    api.reviewSubmission.mockResolvedValue({
      ...review,
      submissionId: '9001',
      studentId: '3001',
      versionNo: 1,
      submissionStatus: 'RETURNED',
    });
  });

  async function openDetail() {
    const { wrapper } = await mountView();
    await wrapper.findAll('button.tab')[1].trigger('click');
    await flushPromises();
    await wrapper.find('table.data-table tbody tr.clickable').trigger('click');
    await flushPromises();
    await wrapper.find('[data-test="open-submission"]').trigger('click');
    await flushPromises();
    return wrapper;
  }

  it('学生新提交后点刷新可看到最新待审记录', async () => {
    vi.mocked(directoryApi.fetchClasses).mockResolvedValue([{ classId: '1001', name: '软件1班' }] as never);
    vi.mocked(directoryApi.fetchRoster).mockResolvedValue({ students: [] } as never);
    api.fetchPendingSubmissions.mockReset();
    api.fetchPendingSubmissions
      .mockResolvedValueOnce([])
      .mockResolvedValue([{ ...pendingRow, submissionId: '9002', studentName: '李同学' }]);

    const { wrapper } = await mountView();
    await wrapper.findAll('button.tab')[1].trigger('click');
    await flushPromises();
    await wrapper.find('table.data-table tbody tr.clickable').trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('暂无符合条件的提交');

    await wrapper.find('[data-test="refresh-pending"]').trigger('click');
    await flushPromises();

    expect(wrapper.text()).toContain('李同学');
    expect(api.fetchPendingSubmissions.mock.calls.length).toBeGreaterThanOrEqual(2);
    wrapper.unmount();
  }, 20000);

  it('退回时必须写明需补齐材料，且带上退回意见提交', async () => {
    const wrapper = await openDetail();

    await wrapper.find('textarea[placeholder="写清问题与需改进点；通过时写评语"]').setValue('分支里没有需求文档');
    await wrapper.find('[data-test="review-return"]').trigger('click');
    await flushPromises();
    expect(api.reviewSubmission).not.toHaveBeenCalled();

    await wrapper.find('input[placeholder="退回时必填"]').setValue('补需求文档后重新提交');
    await wrapper.find('[data-test="review-return"]').trigger('click');
    await flushPromises();

    expect(api.reviewSubmission).toHaveBeenCalledWith('100', '9001', {
      decision: 'RETURNED',
      comment: '分支里没有需求文档',
      requiredFix: '补需求文档后重新提交',
    });
    expect(wrapper.text()).toContain('已退回');
    wrapper.unmount();
  }, 20000);

  it('通过时提交 PASSED 并只作用于当前版本', async () => {
    const wrapper = await openDetail();

    await wrapper.find('textarea[placeholder="写清问题与需改进点；通过时写评语"]').setValue('完成度好');
    const forms = wrapper.findAll('form.paper-form');
    await forms[forms.length - 1].trigger('submit');
    await flushPromises();

    expect(api.reviewSubmission).toHaveBeenCalledWith('100', '9001', {
      decision: 'PASSED',
      comment: '完成度好',
      requiredFix: undefined,
    });
    wrapper.unmount();
  }, 20000);

  it('历史版本展示每版审核意见与改判标记', async () => {
    api.fetchSubmissionDetail.mockResolvedValue({
      ...detail,
      versionNo: 2,
      status: 'SUBMITTED',
      versions: [
        { ...detail.versions[0], status: 'RETURNED', reviews: [review] },
        {
          submissionId: '9002',
          versionNo: 2,
          previousSubmissionId: '9001',
          status: 'SUBMITTED',
          submittedAt: '2026-12-25T04:00:00+08:00',
          reviews: [],
        },
      ],
    });
    const wrapper = await openDetail();

    const text = wrapper.find('[data-test="submission-detail"]').text();
    expect(text).toContain('分支里没有需求文档');
    expect(text).toContain('需补齐：补需求文档后重新提交');
    expect(text).toContain('V1');
    expect(text).toContain('V2');
    wrapper.unmount();
  }, 20000);
});
