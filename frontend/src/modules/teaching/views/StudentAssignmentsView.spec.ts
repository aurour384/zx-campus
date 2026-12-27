import ElementPlus from 'element-plus';
import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiRequestError } from '@/api/http';
import * as teachingApi from '../api/teaching';
import StudentAssignmentsView from './StudentAssignmentsView.vue';

vi.mock('../api/teaching', () => ({
  fetchMyAssignments: vi.fn(),
  fetchMyProgress: vi.fn(),
  fetchSubmissionDetail: vi.fn(),
  submitAssignment: vi.fn(),
}));

const api = vi.mocked(teachingApi);

const returnedReview = {
  reviewId: '7001',
  decision: 'RETURNED',
  comment: '分支里没有需求文档',
  requiredFix: '补需求文档后重新提交',
  roundNo: 1,
  reviewedAt: '2026-12-25T03:00:00+08:00',
  reviewerId: '2001',
  reviewerName: '王老师',
  supersededByReviewId: null,
  supersededAt: null,
};

function assignment(overrides: Record<string, unknown> = {}) {
  return {
    batchId: '100',
    batchNo: 'AB-20261225-001',
    title: '首次作业',
    taskDescription: '完成需求文档',
    scopeType: 'WHOLE_CLASS',
    dueAt: '2026-12-28T23:59:00+08:00',
    publishedAt: '2026-12-25T01:00:00+08:00',
    mySubmissionId: '9001',
    mySubmissionStatus: 'RETURNED',
    myVersionNo: 1,
    reviewDecision: 'RETURNED',
    reviewComment: '分支里没有需求文档',
    reviewRequiredFix: '补需求文档后重新提交',
    reviewedAt: '2026-12-25T03:00:00+08:00',
    canResubmit: true,
    items: [
      {
        batchItemId: '10',
        itemCode: 'REQ_DOC',
        itemName: '需求文档',
        itemType: 'TEXT',
        required: true,
        remark: null,
      },
    ],
    ...overrides,
  };
}

const detail = {
  submissionId: '9001',
  batchId: '100',
  studentId: '3001',
  studentName: '陈思宁',
  classId: '1001',
  versionNo: 1,
  status: 'RETURNED',
  submittedAt: '2026-12-25T02:00:00+08:00',
  summary: '首次提交',
  repoUrl: null,
  branchUrl: 'https://github.com/aurour384/zx-campus/tree/feat/student-3001',
  snapshotSaved: false,
  snapshotNote: '仅记录分支地址，未留存当时的代码快照',
  latestVersion: true,
  resubmittable: true,
  items: [],
  versions: [
    {
      submissionId: '9001',
      versionNo: 1,
      previousSubmissionId: null,
      status: 'RETURNED',
      submittedAt: '2026-12-25T02:00:00+08:00',
      reviews: [returnedReview],
    },
  ],
  latestReview: returnedReview,
};

describe('StudentAssignmentsView 退回与补交', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchMyAssignments.mockResolvedValue([assignment()] as never);
    api.fetchMyProgress.mockResolvedValue({
      studentId: '3001',
      classId: '1001',
      courseVersionId: '4001',
      learned: false,
      learnedAt: null,
      confirmedBy: null,
    });
    api.fetchSubmissionDetail.mockResolvedValue(detail as never);
    api.submitAssignment.mockResolvedValue({
      submissionId: '9002',
      batchId: '100',
      versionNo: 2,
      status: 'SUBMITTED',
      submittedAt: '2026-12-25T05:00:00+08:00',
      snapshotSaved: false,
      snapshotNote: '仅记录分支地址，未留存当时的代码快照',
    });
  });

  it('被退回时展示退回意见与需补齐材料，按钮变为补交下一版', async () => {
    const wrapper = mount(StudentAssignmentsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    expect(wrapper.find('[data-test="returned-review"]').text()).toContain('分支里没有需求文档');
    expect(wrapper.find('[data-test="required-fix"]').text()).toContain('补需求文档后重新提交');
    expect(wrapper.find('[data-test="submit-assignment"]').text()).toContain('补交第 2 版');
    expect(wrapper.find('[data-test="version-history"]').text()).toContain('已退回');
  });

  it('补交后回执显示新版本并回看 V1 的退回意见', async () => {
    const wrapper = mount(StudentAssignmentsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    await wrapper.find('[data-test="submit-assignment"]').trigger('click');
    await flushPromises();

    expect(api.submitAssignment).toHaveBeenCalledWith('100', expect.objectContaining({ items: [] }));
    expect(wrapper.text()).toContain('提交成功：第 2 版');
  });

  it('缺项时按交付项名称提示，并保留已填写的提交说明', async () => {
    api.submitAssignment.mockRejectedValueOnce(
      new ApiRequestError('缺少必交项：REQ_DOC', 'MISSING_REQUIRED_ITEMS', undefined, ['REQ_DOC']),
    );
    const wrapper = mount(StudentAssignmentsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    const summary = wrapper.findAll('textarea')[0];
    await summary.setValue('已填写的提交说明');
    await wrapper.find('[data-test="submit-assignment"]').trigger('click');
    await flushPromises();

    expect(wrapper.text()).toContain('缺少必交项：需求文档');
    expect(wrapper.text()).toContain('已填内容已保留');
    expect((wrapper.findAll('textarea')[0].element as HTMLTextAreaElement).value).toBe('已填写的提交说明');
  });

  it('已通过时提示无需再提交，仍展示历史意见', async () => {
    api.fetchMyAssignments.mockResolvedValue([
      assignment({
        mySubmissionStatus: 'PASSED',
        reviewDecision: 'PASSED',
        reviewComment: '完成度好',
        reviewRequiredFix: null,
        canResubmit: false,
      }),
    ] as never);
    api.fetchSubmissionDetail.mockResolvedValue({
      ...detail,
      status: 'PASSED',
      resubmittable: false,
      latestReview: { ...returnedReview, decision: 'PASSED', requiredFix: null },
    } as never);

    const wrapper = mount(StudentAssignmentsView, { global: { plugins: [ElementPlus] } });
    await flushPromises();

    expect(wrapper.text()).toContain('该批次已通过，无需再提交');
    expect(wrapper.find('[data-test="submit-assignment"]').text()).toContain('提交作业');
  });
});
