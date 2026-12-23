import { h } from 'vue';
import { createRouter, createWebHistory } from 'vue-router';
import DirectoryView from '@/modules/academic/views/DirectoryView.vue';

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
    {
      path: '/academic/directory',
      name: 'academic-directory',
      component: DirectoryView,
      meta: { title: '师生档案与班级名册' },
    },
  ],
});

export default router;
