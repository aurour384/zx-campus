import ElementPlus from 'element-plus';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/modules/platform/stores/auth';
import * as teachingApi from '../api/teaching';
import GrowthResumeView from './GrowthResumeView.vue';

vi.mock('../api/teaching', () => ({
  fetchMyGrowthResume: vi.fn(),
  fetchGrowthResume: vi.fn(),
}));

const api = vi.mocked(teachingApi);

const resume = {
  studentId: '3001',
  studentName: '陈思宁',
  classId: '1001',
  progress: [
    {
      courseVersionId: '4002',
      courseVersionName: 'Web 开发 2026 春',
      learned: true,
      learnedAt: '2026-12-27T10:00:00+08:00',
      confirmedBy: '2001',
      confirmedByName: '张豪',
      updatedAt: '2026-12-27T10:00:00+08:00',
    },
  ],
  works: [
    {
      submissionId: '9001',
      batchId: '100',
      batchNo: 'AB-20261227-001',
      batchTitle: '首次作业',
      classId: '1001',
      courseVersionId: '4002',
      sessionId: '5001',
      teacherId: '2001',
      teacherName: '张豪',
      versionNo: 1,
      status: 'PASSED',
      submittedAt: '2026-12-27T09:00:00+08:00',
      summary: '需求文档与个人分支',
      repoUrl: null,
      branchUrl: 'https://github.com/aurour384/zx-campus/tree/feat/student-3001',
      snapshotSaved: false,
      snapshotNote: '仅记录分支地址，未留存当时的代码快照',
      items: [
        {
          itemCode: 'REQ_DOC',
          itemName: '需求文档',
          itemType: 'TEXT',
          textContent: '需求文档正文',
          fileId: null,
          externalUrl: null,
          missing: false,
        },
        {
          itemCode: 'FILE_DOC',
          itemName: '交付文件',
          itemType: 'FILE',
          textContent: null,
          fileId: '8103',
          externalUrl: null,
          missing: false,
        },
      ],
      reviews: [
        {
          reviewId: '7001',
          decision: 'PASSED',
          comment: '作品完整',
          requiredFix: null,
          roundNo: 1,
          reviewedAt: '2026-12-27T11:00:00+08:00',
          reviewerId: '2001',
          reviewerName: '张豪',
          superseded: false,
        },
      ],
    },
  ],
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
  return mount(GrowthResumeView, { global: { plugins: [ElementPlus, pinia] } });
}

describe('GrowthResumeView 成长履历', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchMyGrowthResume.mockResolvedValue(resume as never);
    api.fetchGrowthResume.mockResolvedValue(resume as never);
  });

  it('学生打开即展示老师确认的进度与已提交作品及审核意见', async () => {
    const wrapper = mountAs('STUDENT');
    await flushPromises();

    expect(api.fetchMyGrowthResume).toHaveBeenCalled();
    const text = wrapper.find('[data-test="growth-resume"]').text();
    expect(text).toContain('已学');
    expect(text).toContain('张豪');
    expect(text).toContain('AB-20261227-001');
    expect(text).toContain('V1');
    expect(text).toContain('已通过');
    expect(text).toContain('需求文档正文');
    expect(text).toContain('文件编号：8103');
    expect(text).toContain('未留存当时的代码快照');
    expect(text).toContain('作品完整');
  });

  it('管理员或教师按学生编号查看，未输入时不请求', async () => {
    const wrapper = mountAs('ADMIN');
    await flushPromises();
    expect(api.fetchGrowthResume).not.toHaveBeenCalled();

    await wrapper.find('[data-test="growth-student-id"]').setValue('3001');
    await wrapper.find('[data-test="growth-load"]').trigger('click');
    await flushPromises();

    expect(api.fetchGrowthResume).toHaveBeenCalledWith('3001');
    expect(wrapper.find('[data-test="growth-resume"]').text()).toContain('陈思宁');
  });
});
