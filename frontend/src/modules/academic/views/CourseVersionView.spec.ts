import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as courseApi from '../api/course';
import CourseVersionView from './CourseVersionView.vue';

vi.mock('../api/course', () => ({
  fetchCourseVersions: vi.fn(),
  createCourseVersion: vi.fn(),
  fetchOutlineItems: vi.fn(),
  addOutlineItem: vi.fn(),
  publishCourseVersion: vi.fn(),
  fetchPublication: vi.fn(),
}));

const api = vi.mocked(courseApi);

const draftVersion = {
  courseVersionId: '4001',
  versionCode: 'V1',
  name: '第一版',
  status: 'DRAFT',
  publishedAt: null,
};

const publishedVersion = {
  ...draftVersion,
  courseVersionId: '4002',
  versionCode: 'V2',
  name: '第二版',
  status: 'PUBLISHED',
  publishedAt: '2026-12-24T00:00:00',
};

const stage = {
  itemId: '1',
  courseVersionId: '4001',
  parentId: null,
  level: 'STAGE' as const,
  name: '阶段一',
  coreTechnology: null,
  standardHours: 2,
  sortOrder: 1,
  status: 'ACTIVE',
  aiReviewed: true,
};

const lesson = {
  itemId: '2',
  courseVersionId: '4001',
  parentId: '1',
  level: 'LESSON' as const,
  name: '课题一',
  coreTechnology: 'Vue',
  standardHours: 6,
  sortOrder: 1,
  status: 'ACTIVE',
  aiReviewed: true,
};

const publication = {
  courseVersionId: '4002',
  versionCode: 'V2',
  name: '第二版',
  stageCount: 1,
  topicCount: 0,
  chapterCount: 0,
  lessonCount: 1,
  totalHours: 6,
  publishedAt: '2026-12-24T00:00:00',
};

describe('CourseVersionView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchCourseVersions.mockResolvedValue([draftVersion, publishedVersion]);
    api.fetchOutlineItems.mockResolvedValue([stage, lesson]);
    api.fetchPublication.mockResolvedValue(publication);
  });

  it('loads outline items and publication summary', async () => {
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    expect(api.fetchOutlineItems).toHaveBeenCalledWith('4001');
    expect(wrapper.text()).toContain('阶段一');
    expect(wrapper.text()).toContain('课题一');
    expect(wrapper.find('[data-test="submit-outline"]').attributes('disabled')).toBeUndefined();

    await wrapper.find('[data-test="version-select"]').setValue('4002');
    await flushPromises();

    expect(api.fetchPublication).toHaveBeenCalledWith('4002');
    expect(wrapper.find('[data-test="publication-summary"]').text()).toContain('累计标准课时 6');
    expect(wrapper.find('[data-test="submit-outline"]').attributes('disabled')).toBeDefined();
  });

  it('creates a course version', async () => {
    api.createCourseVersion.mockResolvedValue({ ...draftVersion, courseVersionId: '4003', versionCode: 'V3', name: '第三版' });
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="submit-version"]').trigger('submit');
    expect(api.createCourseVersion).not.toHaveBeenCalled();

    await wrapper.find('[data-test="version-code"]').setValue('V3');
    await wrapper.find('[data-test="version-name"]').setValue('第三版');
    await wrapper.find('[data-test="submit-version"]').trigger('submit');
    await flushPromises();

    expect(api.createCourseVersion).toHaveBeenCalledWith({ versionCode: 'V3', name: '第三版' });
    expect(wrapper.find('[role="status"]').text()).toContain('课程版本已创建');
  });

  it('requires parent when adding a non-stage item', async () => {
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="outline-level"]').setValue('LESSON');
    await wrapper.find('[data-test="outline-name"]').setValue('课题二');
    await wrapper.find('[data-test="submit-outline"]').trigger('submit');
    await flushPromises();

    expect(api.addOutlineItem).not.toHaveBeenCalled();
    expect(wrapper.find('[role="alert"]').text()).toContain('必须选择上一级目录');
  });

  it('adds an outline item and publishes the version', async () => {
    api.addOutlineItem.mockResolvedValue(lesson);
    api.publishCourseVersion.mockResolvedValue(publication);
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="outline-level"]').setValue('TOPIC');
    await wrapper.find('[data-test="outline-parent"]').setValue('1');
    await wrapper.find('[data-test="outline-name"]').setValue('专题一');
    await wrapper.find('[data-test="submit-outline"]').trigger('submit');
    await flushPromises();

    expect(api.addOutlineItem).toHaveBeenCalledWith({
      courseVersionId: '4001',
      parentId: '1',
      level: 'TOPIC',
      name: '专题一',
      coreTechnology: undefined,
      standardHours: 2,
      sortOrder: 1,
      aiReviewed: true,
    });

    await wrapper.find('[data-test="publish-version"]').trigger('click');
    await flushPromises();

    expect(api.publishCourseVersion).toHaveBeenCalledWith('4001');
    expect(wrapper.find('[role="status"]').text()).toContain('整稿发布完成');
  });
});
