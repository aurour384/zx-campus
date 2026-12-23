import { h } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';

const HomePlaceholder = {
  render: () => h('p', { class: 'placeholder' }, '工程骨架已就绪，等待各业务模块接入页面。'),
};

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      name: 'home',
      component: HomePlaceholder,
      meta: { title: '工作台' },
    },
  ],
});

export default router;
