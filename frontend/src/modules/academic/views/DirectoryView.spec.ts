import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as directoryApi from '../api/directory';
import DirectoryView from './DirectoryView.vue';

vi.mock('../api/directory', () => ({
  fetchTeachers: vi.fn(),
  createTeacher: vi.fn(),
  fetchClasses: vi.fn(),
  createClass: vi.fn(),
  fetchRoster: vi.fn(),
  fetchStudents: vi.fn(),
  fetchUnassignedStudents: vi.fn(),
  createStudent: vi.fn(),
  assignStudentClass: vi.fn(),
}));

const api = vi.mocked(directoryApi);

const teacher = {
  teacherId: '2001',
  employeeNo: 'T2001',
  name: '张豪',
  accountId: '2001',
  teachingDirection: 'Web 全栈',
  qualification: '讲师',
  phone: null,
  email: null,
  status: 'ACTIVE',
};

const classInfo = {
  classId: '1001',
  classCode: 'ZX-2026-A',
  name: '知行课堂-2026春-软件1班',
  headTeacherId: '2001',
  courseVersionId: '4001',
  status: 'ACTIVE',
};

const student = {
  studentId: '3001',
  studentNo: 'S3001',
  name: '陈思宁',
  major: '软件技术',
  phone: null,
  email: null,
  accountId: '3001',
  classId: '1001',
  status: 'ACTIVE',
  unassigned: false,
};

describe('DirectoryView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchTeachers.mockResolvedValue([teacher]);
    api.fetchClasses.mockResolvedValue([classInfo]);
    api.fetchStudents.mockResolvedValue([student]);
    api.fetchUnassignedStudents.mockResolvedValue([]);
    api.fetchRoster.mockResolvedValue({ classInfo, headTeacher: teacher, students: [student] });
  });

  it('loads and displays class roster', async () => {
    const wrapper = mount(DirectoryView);
    await flushPromises();

    expect(api.fetchRoster).toHaveBeenCalledWith('1001');
    expect(wrapper.text()).toContain('知行课堂-2026春-软件1班');
    expect(wrapper.text()).toContain('班主任：张豪');
    expect(wrapper.text()).toContain('S3001');
    expect(wrapper.text()).toContain('陈思宁');
  });

  it('validates and submits teacher creation', async () => {
    api.createTeacher.mockResolvedValue(teacher);
    const wrapper = mount(DirectoryView);
    await flushPromises();

    await wrapper.find('[data-test="submit-teacher"]').trigger('submit');
    expect(api.createTeacher).not.toHaveBeenCalled();
    expect(wrapper.find('[role="alert"]').text()).toContain('工号与姓名不能为空');

    await wrapper.find('[data-test="teacher-employee-no"]').setValue('T2001');
    await wrapper.find('[data-test="teacher-name"]').setValue('张豪');
    await wrapper.find('[data-test="submit-teacher"]').trigger('submit');
    await flushPromises();

    expect(api.createTeacher).toHaveBeenCalledWith({
      employeeNo: 'T2001',
      name: '张豪',
      accountId: undefined,
      teachingDirection: undefined,
    });
    expect(wrapper.find('[role="status"]').text()).toContain('教师已建档');
  });

  it('shows error with retry button when loading fails', async () => {
    api.fetchTeachers.mockRejectedValueOnce(new Error('服务暂时不可用'));
    const wrapper = mount(DirectoryView);
    await flushPromises();

    expect(wrapper.find('[role="alert"]').text()).toContain('服务暂时不可用');
    expect(wrapper.find('[role="alert"] button').text()).toBe('重试');
  });
});
