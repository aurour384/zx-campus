import { createRouter, createWebHistory } from 'vue-router';
import DirectoryView from '@/modules/academic/views/DirectoryView.vue';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/',
      redirect: '/academic/directory',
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
