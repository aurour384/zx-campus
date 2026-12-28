import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import LoginView from './LoginView.vue';

vi.mock('vue-router', () => ({
  useRoute: () => ({ query: {} }),
  useRouter: () => ({ replace: vi.fn() }),
}));

describe('LoginView 演示账号', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it('进入教师端时自动预填该端首个演示账号', () => {
    const wrapper = mount(LoginView, { props: { role: 'TEACHER' } });

    const inputs = wrapper.findAll('input');
    expect((inputs[0].element as HTMLInputElement).value).toBe('teacher');
    expect((inputs[1].element as HTMLInputElement).value).toBe('Zx@12345');
    wrapper.unmount();
  });

  it('只展示当前端的样例，点击后填入账号与统一密码', async () => {
    const wrapper = mount(LoginView, { props: { role: 'TEACHER' } });
    expect(wrapper.text()).toContain('教师端登录');
    expect(wrapper.find('[data-test="demo-account-admin"]').exists()).toBe(false);

    await wrapper.find('[data-test="demo-account-teacher"]').trigger('click');

    const inputs = wrapper.findAll('input');
    expect((inputs[0].element as HTMLInputElement).value).toBe('teacher');
    expect((inputs[1].element as HTMLInputElement).value).toBe('Zx@12345');
    expect(wrapper.text()).toContain('演示账号');
    wrapper.unmount();
  });
});
