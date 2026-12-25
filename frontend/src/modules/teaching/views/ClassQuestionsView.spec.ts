import ElementPlus from 'element-plus';
import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as directoryApi from '@/modules/academic/api/directory';
import { useAuthStore } from '@/modules/platform/stores/auth';
import * as teachingApi from '../api/teaching';
import ClassQuestionsView from './ClassQuestionsView.vue';

vi.mock('../api/teaching', () => ({
  askQuestion: vi.fn(),
  fetchMyQuestions: vi.fn(),
  fetchClassQuestions: vi.fn(),
  followUpQuestion: vi.fn(),
}));

vi.mock('@/modules/academic/api/directory', () => ({
  fetchClasses: vi.fn(),
  fetchRoster: vi.fn(),
}));

const api = vi.mocked(teachingApi);
const directory = vi.mocked(directoryApi);

function question(overrides: Record<string, unknown> = {}) {
  return {
    questionId: '9101',
    classId: '1001',
    className: '软件1班',
    courseVersionId: '4001',
    sessionId: '5001',
    knowledgePoint: '事务隔离',
    studentId: '3001',
    studentName: '陈思宁',
    content: '可重复读为什么仍会幻读',
    status: 'OPEN',
    createdAt: '2026-12-26T10:00:00+08:00',
    followups: [],
    ...overrides,
  };
}

function mountAs(role: string) {
  const pinia = createPinia();
  setActivePinia(pinia);
  const auth = useAuthStore();
  auth.user = {
    accountId: role === 'STUDENT' ? '3001' : '2001',
    username: role.toLowerCase(),
    displayName: role === 'STUDENT' ? '陈思宁' : '张豪',
    roles: [role],
    activeRole: role,
    menus: [],
  };
  return mount(ClassQuestionsView, { global: { plugins: [ElementPlus, pinia] } });
}

describe('ClassQuestionsView 课堂疑问', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchMyQuestions.mockResolvedValue([question()] as never);
    api.fetchClassQuestions.mockResolvedValue([question()] as never);
    directory.fetchClasses.mockResolvedValue([
      { classId: '1001', classCode: 'ZX-A', name: '软件1班' },
    ] as never);
  });

  it('学生提交疑问后显示本人疑问与老师跟进', async () => {
    api.askQuestion.mockResolvedValue(question() as never);
    const wrapper = mountAs('STUDENT');
    await flushPromises();

    expect(wrapper.find('[data-test="my-question-list"]').text()).toContain('可重复读为什么仍会幻读');

    await wrapper.find('textarea[data-test="question-content"]').setValue('索引为什么会失效');
    await wrapper.find('[data-test="submit-question"]').trigger('click');
    await flushPromises();

    expect(api.askQuestion).toHaveBeenCalledWith(
      expect.objectContaining({ content: '索引为什么会失效' }),
    );
  });

  it('负责老师可在疑问下追加跟进意见', async () => {
    api.followUpQuestion.mockResolvedValue(
      question({
        status: 'FOLLOWED',
        followups: [
          {
            followupId: '9201',
            teacherId: '2001',
            teacherName: '张豪',
            content: '下次课用版本链讲幻读',
            createdAt: '2026-12-26T11:00:00+08:00',
          },
        ],
      }) as never,
    );
    const wrapper = mountAs('TEACHER');
    await flushPromises();

    expect(api.fetchClassQuestions).toHaveBeenCalledWith(
      expect.objectContaining({ classId: '1001' }),
    );

    const table = wrapper.findAllComponents({ name: 'ElTable' })[0];
    table.vm.$emit('row-click', question());
    await flushPromises();

    expect(wrapper.find('[data-test="question-detail"]').text()).toContain('可重复读为什么仍会幻读');
    await wrapper.find('textarea[data-test="followup-content"]').setValue('下次课用版本链讲幻读');
    await wrapper.find('[data-test="submit-followup"]').trigger('click');
    await flushPromises();

    expect(api.followUpQuestion).toHaveBeenCalledWith('9101', '下次课用版本链讲幻读');
  });

  it('管理员可查询全部疑问但不显示跟进输入框', async () => {
    const wrapper = mountAs('ADMIN');
    await flushPromises();

    expect(api.fetchClassQuestions).toHaveBeenCalled();
    const table = wrapper.findAllComponents({ name: 'ElTable' })[0];
    table.vm.$emit('row-click', question());
    await flushPromises();

    expect(wrapper.find('[data-test="question-detail"]').exists()).toBe(true);
    expect(wrapper.find('[data-test="submit-followup"]').exists()).toBe(false);
  });
});
