import { createRouter, createWebHistory } from 'vue-router';
import DirectoryView from '@/modules/academic/views/DirectoryView.vue';
import { useAuthStore } from '@/modules/platform/stores/auth';
import { isRoleAllowed } from '@/modules/platform/utils/routeAccess';
import { roleFromSlug } from '@/modules/platform/utils/roleMeta';
import type { RoleCode } from '@/modules/platform/utils/theme';

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login-entry',
      component: () => import('@/modules/platform/views/RoleEntryView.vue'),
      meta: { title: '选择身份', public: true },
    },
    {
      path: '/login/:role(admin|teacher|student)',
      name: 'platform-login',
      component: () => import('@/modules/platform/views/LoginView.vue'),
      props: (route) => ({ role: (roleFromSlug(String(route.params.role)) ?? 'STUDENT') as RoleCode }),
      meta: { title: '登录', public: true },
    },
    {
      path: '/',
      component: () => import('@/modules/platform/layout/PlatformLayout.vue'),
      children: [
        {
          path: '',
          name: 'platform-home',
          component: () => import('@/modules/platform/views/PlatformHomeView.vue'),
          meta: { title: '工作台' },
        },
        {
          path: 'academic/directory',
          name: 'academic-directory',
          component: DirectoryView,
          meta: { title: '师生档案与班级名册' },
        },
        {
          path: 'academic/courses',
          name: 'academic-courses',
          component: () => import('@/modules/academic/views/CourseVersionView.vue'),
          meta: { title: '课程体系与版本发布' },
        },
        {
          path: 'academic/schedule',
          name: 'academic-schedule',
          component: () => import('@/modules/academic/views/ScheduleView.vue'),
          meta: { title: '培养计划与排课' },
        },
        {
          path: 'academic/resources',
          name: 'academic-resources',
          component: () => import('@/modules/academic/views/ResourceDeliveryView.vue'),
          meta: { title: '项目库与资源下发' },
        },
        {
          path: 'teaching/teacher',
          name: 'teaching-teacher',
          component: () => import('@/modules/teaching/views/TeachingWorkspaceView.vue'),
          meta: { title: '授课与作业' },
        },
        {
          path: 'teaching/student',
          name: 'teaching-student',
          component: () => import('@/modules/teaching/views/StudentAssignmentsView.vue'),
          meta: { title: '我的课程与作业' },
        },
        {
          path: 'teaching/questions',
          name: 'teaching-questions',
          component: () => import('@/modules/teaching/views/ClassQuestionsView.vue'),
          meta: { title: '课堂疑问' },
        },
        {
          path: 'teaching/job-assistance',
          name: 'teaching-job-assistance',
          component: () => import('@/modules/teaching/views/JobAssistanceView.vue'),
          meta: { title: '求职材料与岗位' },
        },
        {
          path: 'teaching/learning-assistance',
          name: 'teaching-learning-assistance',
          component: () => import('@/modules/teaching/views/LearningAssistView.vue'),
          meta: { title: '学习与求职辅助', roles: ['ADMIN', 'STUDENT'] },
        },
        {
          path: 'teaching/lesson-prep',
          name: 'teaching-lesson-prep',
          component: () => import('@/modules/teaching/views/LessonPrepView.vue'),
          meta: { title: '备课确认' },
        },
        {
          path: 'teaching/growth-resume',
          name: 'teaching-growth-resume',
          component: () => import('@/modules/teaching/views/GrowthResumeView.vue'),
          meta: { title: '成长履历' },
        },
        {
          path: 'platform/accounts',
          name: 'platform-accounts',
          component: () => import('@/modules/platform/views/AccountRoleView.vue'),
          meta: { title: '账号管理' },
        },
        {
          path: 'platform/dictionaries',
          name: 'platform-dictionaries',
          component: () => import('@/modules/platform/views/DictionariesView.vue'),
          meta: { title: '字典与参数' },
        },
        {
          path: 'platform/messages',
          name: 'platform-messages',
          component: () => import('@/modules/platform/views/MessagesView.vue'),
          meta: { title: '消息与待办' },
        },
        {
          path: 'platform/audit-logs',
          name: 'platform-audit-logs',
          component: () => import('@/modules/platform/views/AuditLogsView.vue'),
          meta: { title: '操作日志' },
        },
        {
          path: 'platform/files',
          name: 'platform-files',
          component: () => import('@/modules/platform/views/FilesView.vue'),
          meta: { title: '文件管理' },
        },
        {
          path: 'platform/videos',
          name: 'platform-videos',
          component: () => import('@/modules/platform/views/VideosView.vue'),
          meta: { title: '课堂录屏' },
        },
        {
          path: 'insight/batch-stats',
          name: 'insight-batch-stats',
          component: () => import('@/modules/insight/views/BatchStatsView.vue'),
          meta: { title: '作业批次统计', roles: ['ADMIN', 'TEACHER'] },
        },
        {
          path: 'insight/ai-invocations',
          name: 'insight-ai-invocations',
          component: () => import('@/modules/insight/views/AiInvocationsView.vue'),
          meta: { title: 'AI 调用记录', roles: ['ADMIN'] },
        },
        {
          path: 'insight/ai-skills',
          name: 'insight-ai-skills',
          component: () => import('@/modules/insight/views/AiSkillsView.vue'),
          meta: { title: '智能体与技能目录', roles: ['ADMIN'] },
        },
        {
          path: 'insight/ai-workflows',
          name: 'insight-ai-workflows',
          component: () => import('@/modules/insight/views/AiWorkflowsView.vue'),
          meta: { title: 'AI 能力编排', roles: ['ADMIN'] },
        },
        {
          path: 'insight/teaching-supervision',
          name: 'insight-teaching-supervision',
          component: () => import('@/modules/insight/views/TeachingSupervisionView.vue'),
          meta: { title: '教学监督与改进', roles: ['ADMIN', 'TEACHER'] },
        },
      ],
    },
    { path: '/:pathMatch(.*)*', redirect: '/' },
  ],
});

router.beforeEach(async (to) => {
  const auth = useAuthStore();
  if (to.meta.public === true) {
    if (!auth.loaded) {
      await auth.loadCurrentUser();
    }
    // 已有有效会话访问登录页时回到当前首页，换端走身份菜单。
    if (auth.user !== null && to.path.startsWith('/login')) {
      return { path: '/' };
    }
    return true;
  }
  if (!auth.loaded) {
    await auth.loadCurrentUser();
  }
  if (auth.user === null) {
    return { name: 'login-entry', query: { redirect: to.fullPath } };
  }
  if (!isRoleAllowed(to.meta.roles, auth.user.activeRole)) {
    // 菜单隐藏之外再按当前活动角色拦截直接输入 URL 访问（后端接口仍会二次校验）。
    return { path: '/', query: { denied: to.fullPath } };
  }
  return true;
});

export default router;
