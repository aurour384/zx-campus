import { flushPromises, mount } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import * as resourceApi from '../api/resource';
import ResourceDeliveryView from './ResourceDeliveryView.vue';

vi.mock('../api/resource', () => ({
  fetchResources: vi.fn(),
  createResource: vi.fn(),
  fetchResourceVersions: vi.fn(),
  addResourceVersion: vi.fn(),
  deliverResource: vi.fn(),
  fetchDeliveries: vi.fn(),
}));

const api = vi.mocked(resourceApi);

const resource = {
  resourceId: '9001',
  resourceCode: 'RES-01',
  name: '项目库一',
  repoUrl: 'https://repo.example/1',
  status: 'ACTIVE',
};

const version = {
  resourceVersionId: '9101',
  resourceId: '9001',
  versionNo: 1,
  checklist: '清单 v1',
  fileRefIds: '3,4',
  status: 'ACTIVE',
};

const delivery = {
  deliveryId: '9201',
  resourceVersionId: '9101',
  resourceName: '项目库一',
  versionNo: 1,
  repoUrl: 'https://repo.example/1',
  checklist: '清单 v1',
  fileRefIds: '3,4',
  classId: '1001',
  teacherId: '2001',
  courseVersionId: null,
  outlineItemId: null,
  status: 'DELIVERED',
  deliveredAt: '2026-12-24T00:00:00',
};

describe('ResourceDeliveryView', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    api.fetchResources.mockResolvedValue([resource]);
    api.fetchResourceVersions.mockResolvedValue([version]);
    api.fetchDeliveries.mockResolvedValue([delivery]);
  });

  it('loads resources, versions and delivery snapshots', async () => {
    const wrapper = mount(ResourceDeliveryView);
    await flushPromises();

    expect(api.fetchResourceVersions).toHaveBeenCalledWith('9001');
    expect(wrapper.text()).toContain('清单 v1');
    expect(wrapper.text()).toContain('3,4');
  });

  it('delivers to a teacher without creating student assignments', async () => {
    api.deliverResource.mockResolvedValue(delivery);
    const wrapper = mount(ResourceDeliveryView);
    await flushPromises();

    await wrapper.find('[data-test="delivery-class"]').setValue('1001');
    await wrapper.find('[data-test="delivery-teacher"]').setValue('2001');
    await wrapper.find('[data-test="submit-delivery"]').trigger('submit');
    await flushPromises();

    expect(api.deliverResource).toHaveBeenCalledWith({
      resourceVersionId: '9101',
      classId: '1001',
      teacherId: '2001',
      courseVersionId: undefined,
      outlineItemId: undefined,
    });
    expect(wrapper.find('[role="status"]').text()).toContain('学生端不产生作业');
  });
});
