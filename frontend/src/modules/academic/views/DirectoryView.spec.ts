import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { useAuthStore } from '@/modules/platform/stores/auth';
import * as directoryApi from '../api/directory';
import DirectoryView from './DirectoryView.vue';

vi.mock('../api/directory', () => ({
  fetchTeachers: vi.fn(),
  createTeacher: vi.fn(),
  bindTeacherAccount: vi.fn(),
  fetchClasses: vi.fn(),
  createClass: vi.fn(),
  fetchRoster: vi.fn(),
  fetchStudents: vi.fn(),
  fetchUnassignedStudents: vi.fn(),
  createStudent: vi.fn(),
  assignStudentClass: vi.fn(),
}));

const api = vi.mocked(directoryApi);

const adminUser = {
  accountId: '9001',
  username: 'admin',
  displayName: '系统管理员',
  roles: ['ADMIN'],
  activeRole: 'ADMIN',
  menus: [],
};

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
    setActivePinia(createPinia());
    const auth = useAuthStore();
    auth.user = { ...adminUser };
    auth.loaded = true;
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

  it('shows class name instead of class id after transfer', async () => {
    const secondClass = { ...classInfo, classId: '1002', classCode: 'ZX-2026-B', name: '知行课堂-2026春-软件2班' };
    api.fetchClasses.mockResolvedValue([classInfo, secondClass]);
    api.assignStudentClass.mockResolvedValue({ ...student, classId: '1002' });
    const wrapper = mount(DirectoryView);
    await flushPromises();

    await wrapper.find('[data-test="transfer-3001"]').setValue('1002');
    await wrapper.find('[data-test="transfer-3001"]').trigger('change');
    await wrapper.findAll('button').find(btn => btn.text() === '分班 / 转班')!.trigger('click');
    await flushPromises();

    expect(api.assignStudentClass).toHaveBeenCalledWith('3001', '1002');
    expect(wrapper.find('[role="status"]').text()).toContain('知行课堂-2026春-软件2班');
  });

  it('binds teacher account through the rebind entry', async () => {
    api.bindTeacherAccount.mockResolvedValue({ ...teacher, accountId: '9001' });
    const wrapper = mount(DirectoryView);
    await flushPromises();

    await wrapper.find('[data-test="bind-account-2001"]').setValue('9001');
    await wrapper.find('[data-test="submit-bind-2001"]').trigger('click');
    await flushPromises();

    expect(api.bindTeacherAccount).toHaveBeenCalledWith('2001', '9001');
    expect(wrapper.find('[role="status"]').text()).toContain('已绑定账号 9001');
  });

  it('shows error with retry button when loading fails', async () => {
    api.fetchTeachers.mockRejectedValueOnce(new Error('服务暂时不可用'));
    const wrapper = mount(DirectoryView);
    await flushPromises();

    expect(wrapper.find('[role="alert"]').text()).toContain('服务暂时不可用');
    expect(wrapper.find('[role="alert"] button').text()).toBe('重试');
  });

  it('teacher role only loads classes and hides admin forms', async () => {
    const auth = useAuthStore();
    auth.user = { ...adminUser, roles: ['TEACHER'], activeRole: 'TEACHER' };
    const wrapper = mount(DirectoryView);
    await flushPromises();

    expect(api.fetchClasses).toHaveBeenCalled();
    expect(api.fetchTeachers).not.toHaveBeenCalled();
    expect(api.fetchStudents).not.toHaveBeenCalled();
    expect(api.fetchUnassignedStudents).not.toHaveBeenCalled();
    expect(api.fetchRoster).toHaveBeenCalledWith('1001');
    expect(wrapper.find('[data-test="submit-teacher"]').exists()).toBe(false);
    expect(wrapper.find('[data-test="submit-class"]').exists()).toBe(false);
    expect(wrapper.find('[data-test="submit-student"]').exists()).toBe(false);
    expect(wrapper.text()).toContain('当前角色仅可查看班级名册');
    expect(wrapper.text()).toContain('S3001');
    expect(wrapper.text()).toContain('陈思宁');
  });

  it('treats multi-role account with non-admin active role as teacher', async () => {
    const auth = useAuthStore();
    auth.user = { ...adminUser, roles: ['ADMIN', 'TEACHER'], activeRole: 'TEACHER' };
    const wrapper = mount(DirectoryView);
    await flushPromises();

    expect(api.fetchTeachers).not.toHaveBeenCalled();
    expect(api.fetchClasses).toHaveBeenCalled();
    expect(api.fetchRoster).toHaveBeenCalledWith('1001');
    expect(wrapper.find('[data-test="submit-teacher"]').exists()).toBe(false);
  });
});
