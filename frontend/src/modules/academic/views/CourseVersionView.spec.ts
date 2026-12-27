import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as courseApi from '../api/course';
import CourseVersionView from './CourseVersionView.vue';

vi.mock('../api/course', () => ({
  fetchCourseVersions: vi.fn(),
  createCourseVersion: vi.fn(),
  fetchOutlineItems: vi.fn(),
  addOutlineItem: vi.fn(),
  importOutlineItems: vi.fn(),
  exportOutlineItems: vi.fn(),
  publishCourseVersion: vi.fn(),
  fetchPublication: vi.fn(),
  reviseCourseVersion: vi.fn(),
  compareCourseVersions: vi.fn(),
  generateCourseDraft: vi.fn(),
  reviewCourseDraft: vi.fn(),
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

  it('exports only the rows matching the current filter', async () => {
    api.exportOutlineItems.mockResolvedValue([lesson]);
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="filter-keyword"]').setValue('Vue');
    await wrapper.find('[data-test="filter-level"]').setValue('LESSON');
    await wrapper.find('[data-test="export-outline"]').trigger('click');
    await flushPromises();

    expect(api.exportOutlineItems).toHaveBeenCalledWith('4001', {
      keyword: 'Vue',
      level: 'LESSON',
      status: '',
      aiReviewed: undefined,
    });
    expect(wrapper.find('[role="status"]').text()).toContain('已导出当前筛选范围的 1 项目录');
  });

  it('imports outline rows and reports skipped duplicates', async () => {
    api.importOutlineItems.mockResolvedValue({ created: 1, skipped: 1, skippedNames: ['课题一'], items: [lesson] });
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    const file = new File(
      [JSON.stringify({ rows: [{ level: 'LESSON', name: '课题一', standardHours: 4, owner: '张三' }] })],
      'topics.json',
      { type: 'application/json' },
    );
    const input = wrapper.find('[data-test="import-file"]').element as HTMLInputElement;
    Object.defineProperty(input, 'files', { value: [file] });
    await wrapper.find('[data-test="import-file"]').trigger('change');
    await flushPromises();

    expect(api.importOutlineItems).toHaveBeenCalledWith('4001', {
      rows: [{ level: 'LESSON', name: '课题一', standardHours: 4, owner: '张三' }],
    });
    expect(wrapper.find('[role="status"]').text()).toContain('新增 1 项，跳过同名 1 项');
  });

  it('revises a published version into a draft', async () => {
    api.reviseCourseVersion.mockResolvedValue({
      courseVersionId: '4003',
      versionCode: 'V2-r1',
      name: '第二版修订',
      status: 'DRAFT',
      sourceCourseVersionId: '4002',
      sourceVersionCode: 'V2',
      copiedItems: 2,
      items: [stage, lesson],
      createdAt: '2026-12-24T00:00:00',
    });
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="version-select"]').setValue('4002');
    await flushPromises();
    await wrapper.find('[data-test="revise-version"]').trigger('click');
    await flushPromises();

    expect(api.reviseCourseVersion).toHaveBeenCalledWith('4002');
    expect(wrapper.find('[role="status"]').text()).toContain('已生成修订稿');
  });

  it('submits draft item ids for manual review through the real contract', async () => {
    api.generateCourseDraft.mockResolvedValue({
      courseVersionId: '4001',
      versionCode: 'V1',
      invocationId: '7701',
      taskId: null,
      simulated: false,
      unreviewedCount: 2,
      outlineItems: [
        {
          itemId: 'a1',
          courseVersionId: '4001',
          parentId: null,
          level: 'STAGE' as const,
          name: '阶段一',
          coreTechnology: null,
          standardHours: 2,
          sortOrder: 1,
          status: 'DRAFT',
          aiReviewed: false,
        },
        {
          itemId: 'a2',
          courseVersionId: '4001',
          parentId: 'a1',
          level: 'TOPIC' as const,
          name: '专题一',
          coreTechnology: null,
          standardHours: 2,
          sortOrder: 2,
          status: 'DRAFT',
          aiReviewed: false,
        },
      ],
    });
    api.reviewCourseDraft.mockResolvedValue({
      courseVersionId: '4001',
      reviewedCount: 2,
      unreviewedCount: 0,
      canPublish: true,
    });
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="version-select"]').setValue('4001');
    await flushPromises();
    await wrapper.find('[data-test="generate-draft"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-test="draft-result"]').text()).toContain('2 条');
    expect(api.generateCourseDraft).toHaveBeenCalledWith('4001');

    await wrapper.find('[data-test="review-draft"]').trigger('click');
    await flushPromises();

    expect(api.reviewCourseDraft).toHaveBeenCalledWith('4001', ['a1', 'a2']);
    expect(wrapper.find('[role="status"]').text()).toContain('已核对 2 条');
  });

  it('compares two versions and lists changed entries', async () => {
    api.compareCourseVersions.mockResolvedValue({
      base: { courseVersionId: '4001', versionCode: 'V1', name: '第一版', status: 'PUBLISHED', publishedAt: null },
      target: { courseVersionId: '4002', versionCode: 'V2', name: '第二版', status: 'PUBLISHED', publishedAt: null },
      baseSummary: { stageCount: 1, topicCount: 0, chapterCount: 0, lessonCount: 1, totalHours: 6 },
      targetSummary: { stageCount: 1, topicCount: 0, chapterCount: 0, lessonCount: 1, totalHours: 8 },
      hoursDelta: 2,
      counts: { added: 0, removed: 0, moved: 0, modified: 1, unchanged: 1 },
      changes: [
        {
          changeType: 'MODIFIED',
          level: 'LESSON',
          name: '课题一',
          path: '阶段一/课题一',
          basePath: '阶段一/课题一',
          targetPath: '阶段一/课题一',
          changedFields: [{ field: 'standardHours', baseValue: '6', targetValue: '8' }],
        },
        {
          changeType: 'UNCHANGED',
          level: 'STAGE',
          name: '阶段一',
          path: '阶段一',
          basePath: '阶段一',
          targetPath: '阶段一',
          changedFields: [],
        },
      ],
    });
    const wrapper = mount(CourseVersionView);
    await flushPromises();

    await wrapper.find('[data-test="compare-target"]').setValue('4002');
    await wrapper.find('[data-test="compare-versions"]').trigger('click');
    await flushPromises();

    expect(api.compareCourseVersions).toHaveBeenCalledWith('4001', '4002');
    expect(wrapper.find('[data-test="compare-summary"]').text()).toContain('课时差 +2');
    const rows = wrapper.findAll('[data-test="compare-changes"] tbody tr');
    expect(rows).toHaveLength(1);
    expect(rows[0].text()).toContain('MODIFIED');
  });
});
