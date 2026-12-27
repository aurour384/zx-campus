import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as courseApi from '../api/course';
import * as directoryApi from '../api/directory';
import * as scheduleApi from '../api/schedule';
import ScheduleView from './ScheduleView.vue';

vi.mock('../api/directory', () => ({
  fetchClasses: vi.fn(),
  fetchTeachers: vi.fn(),
}));
vi.mock('../api/course', () => ({
  fetchCourseVersions: vi.fn(),
  fetchOutlineItems: vi.fn(),
}));
vi.mock('../api/schedule', () => ({
  fetchTrainingPlans: vi.fn(),
  fetchSessions: vi.fn(),
  fetchAssignments: vi.fn(),
  createTrainingPlan: vi.fn(),
  assignTeacher: vi.fn(),
  createSession: vi.fn(),
  rescheduleSession: vi.fn(),
  cancelSession: vi.fn(),
  fetchSessionReschedules: vi.fn(),
}));

const directory = vi.mocked(directoryApi);
const course = vi.mocked(courseApi);
const schedule = vi.mocked(scheduleApi);

const classInfo = {
  classId: '1001',
  classCode: 'ZX-2026-A',
  name: '知行课堂-2026春-软件1班',
  headTeacherId: '2001',
  courseVersionId: '4001',
  status: 'ACTIVE',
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

const version = {
  courseVersionId: '4001',
  versionCode: 'V1',
  name: '第一版',
  status: 'PUBLISHED',
  publishedAt: '2026-12-24T00:00:00',
};

const plan = {
  trainingPlanId: '6001',
  classId: '1001',
  courseVersionId: '4001',
  name: '2026春培养计划',
  status: 'ACTIVE',
};

const lesson = {
  itemId: '400101',
  courseVersionId: '4001',
  parentId: '1',
  level: 'LESSON' as const,
  name: '课题一',
  coreTechnology: null,
  standardHours: 6,
  sortOrder: 1,
  status: 'ACTIVE',
  aiReviewed: true,
};

const session = {
  sessionId: '5001',
  trainingPlanId: '6001',
  classId: '1001',
  teacherId: '2001',
  outlineItemId: '400101',
  classroom: 'A101',
  sessionDate: '2026-12-25',
  startTime: '09:00',
  endTime: '10:00',
  status: 'SCHEDULED',
};

describe('ScheduleView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    directory.fetchClasses.mockResolvedValue([classInfo]);
    directory.fetchTeachers.mockResolvedValue([teacher]);
    course.fetchCourseVersions.mockResolvedValue([version]);
    course.fetchOutlineItems.mockResolvedValue([lesson]);
    schedule.fetchTrainingPlans.mockResolvedValue([plan]);
    schedule.fetchSessions.mockResolvedValue([session]);
    schedule.fetchAssignments.mockResolvedValue([]);
  });

  it('loads plans, assignments and sessions', async () => {
    const wrapper = mount(ScheduleView);
    await flushPromises();

    expect(schedule.fetchAssignments).toHaveBeenCalledWith('6001');
    expect(course.fetchOutlineItems).toHaveBeenCalledWith('4001');
    expect(wrapper.text()).toContain('知行课堂-2026春-软件1班');
    expect(wrapper.text()).toContain('A101');
    expect(wrapper.find('[data-test="reschedule-5001"]').exists()).toBe(true);
  });

  it('creates a training plan', async () => {
    schedule.createTrainingPlan.mockResolvedValue(plan);
    const wrapper = mount(ScheduleView);
    await flushPromises();

    await wrapper.find('[data-test="submit-plan"]').trigger('submit');
    expect(schedule.createTrainingPlan).not.toHaveBeenCalled();

    await wrapper.find('[data-test="plan-class"]').setValue('1001');
    await wrapper.find('[data-test="plan-name"]').setValue('2026春培养计划');
    await wrapper.find('[data-test="submit-plan"]').trigger('submit');
    await flushPromises();

    expect(schedule.createTrainingPlan).toHaveBeenCalledWith({
      classId: '1001',
      courseVersionId: '4001',
      name: '2026春培养计划',
    });
    expect(wrapper.find('[role="status"]').text()).toContain('培养计划已建立');
  });

  it('assigns a teacher and schedules a session', async () => {
    schedule.assignTeacher.mockResolvedValue({
      assignmentId: '7001',
      trainingPlanId: '6001',
      outlineItemId: '400101',
      teacherId: '2001',
      status: 'ACTIVE',
    });
    schedule.createSession.mockResolvedValue(session);
    const wrapper = mount(ScheduleView);
    await flushPromises();

    await wrapper.find('[data-test="assignment-lesson"]').setValue('400101');
    await wrapper.find('[data-test="assignment-teacher"]').setValue('2001');
    await wrapper.find('[data-test="submit-assignment"]').trigger('submit');
    await flushPromises();
    expect(schedule.assignTeacher).toHaveBeenCalledWith({
      trainingPlanId: '6001',
      outlineItemId: '400101',
      teacherId: '2001',
    });

    await wrapper.find('[data-test="session-lesson"]').setValue('400101');
    await wrapper.find('[data-test="session-teacher"]').setValue('2001');
    await wrapper.find('[data-test="session-classroom"]').setValue('A101');
    await wrapper.find('[data-test="session-date"]').setValue('2026-12-25');
    await wrapper.find('[data-test="submit-session"]').trigger('submit');
    await flushPromises();

    expect(schedule.createSession).toHaveBeenCalledWith({
      trainingPlanId: '6001',
      outlineItemId: '400101',
      teacherId: '2001',
      classroom: 'A101',
      sessionDate: '2026-12-25',
      startTime: '09:00',
      endTime: '10:00',
    });
    expect(wrapper.find('[role="status"]').text()).toContain('已排课');
  });

  it('reschedules and cancels a planned session', async () => {
    schedule.rescheduleSession.mockResolvedValue({ ...session, classroom: 'B202' });
    schedule.cancelSession.mockResolvedValue({ ...session, status: 'CANCELLED' });
    schedule.fetchSessionReschedules.mockResolvedValue([]);
    const wrapper = mount(ScheduleView);
    await flushPromises();

    await wrapper.find('[data-test="reschedule-classroom-5001"]').setValue('B202');
    await wrapper.find('[data-test="reschedule-reason-5001"]').setValue('教师临时请假');
    await wrapper.find('[data-test="reschedule-5001"]').trigger('click');
    await flushPromises();

    expect(schedule.rescheduleSession).toHaveBeenCalledWith('5001', {
      classroom: 'B202',
      sessionDate: '2026-12-25',
      startTime: '09:00',
      endTime: '10:00',
      reason: '教师临时请假',
    });

    await wrapper.find('[data-test="cancel-5001"]').trigger('click');
    await flushPromises();
    expect(schedule.cancelSession).toHaveBeenCalledWith('5001');
  });

  it('shows reschedule records kept for a session', async () => {
    schedule.fetchSessionReschedules.mockResolvedValue([{
      rescheduleId: '9001',
      sessionId: '5001',
      oldSessionDate: '2026-12-25',
      oldStartTime: '09:00',
      oldEndTime: '10:00',
      oldClassroom: 'A101',
      newSessionDate: '2026-12-26',
      newStartTime: '14:00',
      newEndTime: '15:00',
      newClassroom: 'B202',
      reason: '教师临时请假',
      operator: 'admin',
      createdAt: '2026-12-27T01:00:00',
    }]);
    const wrapper = mount(ScheduleView);
    await flushPromises();

    await wrapper.find('[data-test="reschedule-history-5001"]').trigger('click');
    await flushPromises();

    expect(schedule.fetchSessionReschedules).toHaveBeenCalledWith('5001');
    const panel = wrapper.find('[data-test="reschedule-history-panel"]');
    expect(panel.text()).toContain('教师临时请假');
    expect(panel.text()).toContain('A101');
    expect(panel.text()).toContain('B202');
    expect(panel.text()).toContain('admin');
  });
});
