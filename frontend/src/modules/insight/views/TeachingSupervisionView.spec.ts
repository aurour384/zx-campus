import { flushPromises, mount } from '@vue/test-utils';
import ElementPlus from 'element-plus';
import { createPinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as api from '../api/teachingSupervision';
import type { TeachingIssue } from '../types';
import { useAuthStore } from '@/modules/platform/stores/auth';
import TeachingSupervisionView from './TeachingSupervisionView.vue';

vi.mock('../api/teachingSupervision', () => ({
  fetchTeachingIssues: vi.fn(),
  fetchTeachingIssueDetail: vi.fn(),
  createTeachingIssue: vi.fn(),
  submitTeachingEvidence: vi.fn(),
  reviewTeachingIssue: vi.fn(),
  fetchEvidenceReferences: vi.fn(),
}));

const assignedIssue: TeachingIssue = {
  id: 1,
  scopeType: 'CLASS',
  scopeRef: 'class-01',
  title: '备课提问环节不足',
  description: '课堂提问较少',
  recordType: 'LESSON_PLAN',
  recordRef: 'lesson-plan-2026-12-23',
  teacherId: 'teacher-01',
  requirement: '补充课堂提问环节的设计说明',
  status: 'ASSIGNED',
  createdBy: 'supervisor-01',
  followUpReason: null,
  closedBy: null,
  closedAt: null,
  closeType: null,
  closeNote: null,
  createdAt: '2026-12-23T19:00:00',
  updatedAt: '2026-12-23T19:00:00',
  evidences: [],
};

const submittedIssue: TeachingIssue = {
  ...assignedIssue,
  status: 'EVIDENCE_SUBMITTED',
  evidences: [
    {
      id: 1,
      evidenceType: 'REVISED_LESSON_PLAN',
      evidenceRef: 'lesson-plan-v2',
      description: '已补充提问环节',
      submittedBy: 'teacher-01',
      outcome: 'PENDING',
      submittedAt: '2026-12-23T19:10:00',
      reviewedAt: null,
    },
  ],
};

const closedIssue: TeachingIssue = {
  ...submittedIssue,
  status: 'CLOSED',
  closedBy: 'supervisor-01',
  closedAt: '2026-12-23T19:20:00',
  closeType: 'IMPROVED',
  closeNote: '核对通过',
  evidences: [{ ...submittedIssue.evidences[0], outcome: 'ACCEPTED', reviewedAt: '2026-12-23T19:20:00' }],
};

function mountView(activeRole: 'ADMIN' | 'TEACHER' = 'ADMIN') {
  const pinia = createPinia();
  const auth = useAuthStore(pinia);
  auth.user = { activeRole } as never;
  return mount(TeachingSupervisionView, {
    global: { plugins: [ElementPlus, pinia] },
    attachTo: document.body,
  });
}

describe('TeachingSupervisionView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.mocked(api.fetchTeachingIssues).mockResolvedValue([assignedIssue]);
    vi.mocked(api.fetchTeachingIssueDetail).mockResolvedValue(assignedIssue);
    vi.mocked(api.submitTeachingEvidence).mockResolvedValue(submittedIssue);
    vi.mocked(api.reviewTeachingIssue).mockResolvedValue(closedIssue);
    vi.mocked(api.fetchEvidenceReferences).mockResolvedValue([
      {
        referenceNo: 'TR-SUBMISSION-2',
        recordType: 'SUBMISSION_VERSION',
        title: '联动验证作业 · V2',
        summary: 'PASSED',
      },
    ]);
  });

  it('加载问题列表并展示状态与关联原记录', async () => {
    const wrapper = mountView();
    await flushPromises();

    expect(api.fetchTeachingIssues).toHaveBeenCalledTimes(1);
    expect(wrapper.text()).toContain('教学监督与改进');
    expect(wrapper.text()).not.toContain('待接入');
    expect(wrapper.text()).not.toContain('已接入乙侧证据引用');
    expect(wrapper.text()).toContain('备课提问环节不足');
    expect(wrapper.text()).toContain('待改进');
    expect(wrapper.text()).toContain('lesson-plan-2026-12-23');
    wrapper.unmount();
  });

  it('新建问题表单按甲侧主数据引用口径提供字典下拉', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '新建问题')!.trigger('click');
    await flushPromises();

    expect(document.body.textContent).toContain('课程版本');
    expect(document.body.textContent).toContain('备课包（教案包）');
    expect(document.body.textContent).toContain('乙侧证据引用');
    expect(api.fetchEvidenceReferences).toHaveBeenCalled();
    const scopeRefInput = document.body.querySelector('input[placeholder*="甲侧主数据 id"]') as HTMLInputElement;
    expect(scopeRefInput).toBeTruthy();
    wrapper.unmount();
    document.body.innerHTML = '';
  });

  it('列表加载失败时展示错误并可重试', async () => {
    vi.mocked(api.fetchTeachingIssues).mockRejectedValueOnce(new Error('网络异常'));
    const wrapper = mountView();
    await flushPromises();
    expect(wrapper.text()).toContain('问题列表加载失败：网络异常');
    await wrapper.findAll('button').find((btn) => btn.text() === '重试')!.trigger('click');
    await flushPromises();
    expect(wrapper.text()).toContain('备课提问环节不足');
    wrapper.unmount();
  });

  it('详情中提交改进证据，不会自动办结', async () => {
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();
    expect(document.body.textContent).toContain('改进要求');
    expect(document.body.textContent).toContain('改进证据');

    const refInput = document.body.querySelector('.action-block input[placeholder*="记录或文件引用"]') as HTMLInputElement;
    refInput.value = 'lesson-plan-v2';
    refInput.dispatchEvent(new Event('input'));
    await flushPromises();

    const submitButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '提交证据');
    submitButton!.click();
    await flushPromises();

    expect(api.submitTeachingEvidence).toHaveBeenCalledWith(1, {
      evidenceType: 'REVISED_LESSON_PLAN',
      evidenceRef: 'lesson-plan-v2',
      description: undefined,
      operator: 'teacher-01',
    });
    expect(document.body.textContent).toContain('已提交证据，待核对');
    wrapper.unmount();
  });

  it('已提交证据后可核对办结或继续跟进', async () => {
    vi.mocked(api.fetchTeachingIssueDetail).mockResolvedValue(submittedIssue);
    const wrapper = mountView();
    await flushPromises();

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();

    const closeButton = Array.from(document.body.querySelectorAll('button'))
      .find((btn) => btn.textContent?.trim() === '核对办结');
    expect(closeButton).toBeTruthy();
    closeButton!.click();
    await flushPromises();

    expect(api.reviewTeachingIssue).toHaveBeenCalledWith(1, {
      operator: 'supervisor-01',
      decision: 'CLOSE',
      note: undefined,
    });
    wrapper.unmount();
  });

  it('教师端隐藏管理者的新建与复核操作', async () => {
    vi.mocked(api.fetchTeachingIssueDetail).mockResolvedValue(submittedIssue);
    const wrapper = mountView('TEACHER');
    await flushPromises();
    expect(wrapper.findAll('button').some((btn) => btn.text() === '新建问题')).toBe(false);

    await wrapper.findAll('button').find((btn) => btn.text() === '详情')!.trigger('click');
    await flushPromises();
    expect(document.body.textContent).toContain('提交改进证据（老师）');
    const buttonTexts = Array.from(document.body.querySelectorAll('button')).map((btn) => btn.textContent?.trim() ?? '');
    expect(buttonTexts).not.toContain('核对办结');
    expect(buttonTexts).not.toContain('继续跟进');
    wrapper.unmount();
    document.body.innerHTML = '';
  });
});
