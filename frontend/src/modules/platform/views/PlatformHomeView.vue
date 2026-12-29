<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useAuthStore } from '../stores/auth';
import { fetchMessages } from '../api/messages';
import { buildNavGroups, roleLabels } from '../utils/navGroups';
import { fetchBatches, fetchClassQuestions, fetchMyAssignments, fetchMyProgress } from '@/modules/teaching/api/teaching';
import { fetchClasses } from '@/modules/academic/api/directory';
import type { BatchSummary, ClassQuestionView, MyAssignmentView, StudentProgressView } from '@/modules/teaching/types';
import type { MessageView } from '../types';

const auth = useAuthStore();

const role = computed(() => auth.user?.activeRole ?? null);
const isStudent = computed(() => role.value === 'STUDENT');
const isTeacher = computed(() => role.value === 'TEACHER');
const isAdmin = computed(() => role.value === 'ADMIN');
const roleText = computed(() => roleLabels[role.value ?? ''] ?? '未分配角色');
const groups = computed(() => buildNavGroups(role.value, auth.user?.menus ?? []));

const today = new Date();
const dateText = computed(() =>
  today.toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' }),
);

const greeting = computed(() => {
  const name = auth.user?.displayName ?? '';
  const hour = today.getHours();
  const word = hour < 11 ? '早上好' : hour < 18 ? '下午好' : '晚上好';
  return `${name}，${word}。`;
});

const title = computed(() => {
  if (isStudent.value) {
    return greeting.value;
  }
  return isTeacher.value ? '今日教学' : '管理首页';
});

const guide = computed(() => {
  if (isStudent.value) {
    return '先看要改的作业，再看老师留下的那句话。';
  }
  if (isTeacher.value) {
    return '今天教什么，接着批哪份。';
  }
  return '先看需要人处理的事项，再进获权的教务与平台功能。';
});

/* ---------- 学生：先处理与最近批注 ---------- */
const assignments = ref<MyAssignmentView[]>([]);
const progress = ref<StudentProgressView | null>(null);
const studentLoading = ref(false);
const studentError = ref('');

const returnStatusLabel: Record<string, string> = {
  RETURNED: '需修改',
  SUBMITTED: '待批改',
  PASSED: '已通过',
};

function assignmentStatus(row: MyAssignmentView): string {
  return row.mySubmissionStatus ? (returnStatusLabel[row.mySubmissionStatus] ?? '状态待核实') : '待提交';
}

function statusTagClass(row: MyAssignmentView): string {
  if (row.mySubmissionStatus === 'RETURNED') return 'tag--danger';
  if (row.mySubmissionStatus === 'PASSED') return 'tag--success';
  if (row.mySubmissionStatus === 'SUBMITTED') return 'tag--warn';
  return '';
}

const pendingWork = computed(() => {
  const rank = (row: MyAssignmentView): number => {
    if (row.mySubmissionStatus === 'RETURNED') return 0;
    if (row.mySubmissionStatus === null) return 1;
    if (row.mySubmissionStatus === 'SUBMITTED') return 2;
    return 3;
  };
  return assignments.value
    .filter((row) => row.mySubmissionStatus !== 'PASSED')
    .slice()
    .sort((a, b) => rank(a) - rank(b) || a.dueAt.localeCompare(b.dueAt))
    .slice(0, 4);
});

const latestReview = computed(() => {
  const reviewed = assignments.value
    .filter((row) => row.reviewComment)
    .slice()
    .sort((a, b) => (b.reviewedAt ?? '').localeCompare(a.reviewedAt ?? ''));
  return reviewed[0] ?? null;
});

/* ---------- 教师：待批与待跟进 ---------- */
const batches = ref<BatchSummary[]>([]);
const questions = ref<ClassQuestionView[]>([]);
const teacherLoading = ref(false);
const batchError = ref('');
const questionError = ref('');

const waitingBatches = computed(() =>
  batches.value
    .filter((batch) => batch.pendingCount > 0)
    .slice()
    .sort((a, b) => a.dueAt.localeCompare(b.dueAt))
    .slice(0, 5),
);

const pendingTotal = computed(() => batches.value.reduce((sum, batch) => sum + batch.pendingCount, 0));

const openQuestions = computed(() =>
  questions.value.filter((question) => question.status !== 'FOLLOWED').slice(0, 5),
);

/* ---------- 管理员：待办 ---------- */
const todos = ref<MessageView[]>([]);
const adminLoading = ref(false);
const adminError = ref('');

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '暂时未能加载';
}

function shortTime(value: string | null | undefined): string {
  if (!value) return '—';
  return value.replace('T', ' ').slice(0, 16);
}

function hoursLate(dueAt: string): number {
  const ts = Date.parse(dueAt.replace(' ', 'T'));
  if (Number.isNaN(ts)) return 0;
  return Math.max(0, Math.floor((Date.now() - ts) / 3_600_000));
}

function daysAgo(reviewedAt: string | null): number {
  if (!reviewedAt) return 0;
  const ts = Date.parse(reviewedAt.replace(' ', 'T'));
  if (Number.isNaN(ts)) return 0;
  return Math.max(0, Math.floor((Date.now() - ts) / 86_400_000));
}

async function loadStudent(): Promise<void> {
  studentLoading.value = true;
  studentError.value = '';
  try {
    assignments.value = await fetchMyAssignments();
    progress.value = await fetchMyProgress();
  } catch (err) {
    studentError.value = messageOf(err);
  } finally {
    studentLoading.value = false;
  }
}

async function loadTeacher(): Promise<void> {
  teacherLoading.value = true;
  batchError.value = '';
  questionError.value = '';
  try {
    const [batchResult, classResult] = await Promise.allSettled([fetchBatches(), fetchClasses()]);
    if (batchResult.status === 'fulfilled') {
      batches.value = batchResult.value;
    } else {
      batchError.value = messageOf(batchResult.reason);
    }
    if (classResult.status === 'fulfilled') {
      // 课堂疑问按班级取数；跨班汇总只做去重，不推测教师看不到的班级。
      const lists = await Promise.all(
        classResult.value.map((item) =>
          fetchClassQuestions({ classId: item.classId }).catch(() => [] as ClassQuestionView[]),
        ),
      );
      const seen = new Map<string, ClassQuestionView>();
      lists.flat().forEach((question) => seen.set(question.questionId, question));
      questions.value = [...seen.values()];
    } else {
      questionError.value = messageOf(classResult.reason);
    }
  } finally {
    teacherLoading.value = false;
  }
}

async function loadAdmin(): Promise<void> {
  adminLoading.value = true;
  adminError.value = '';
  try {
    todos.value = await fetchMessages('todo');
  } catch (err) {
    adminError.value = messageOf(err);
  } finally {
    adminLoading.value = false;
  }
}

onMounted(() => {
  if (isStudent.value) {
    void loadStudent();
  } else if (isTeacher.value) {
    void loadTeacher();
  } else if (isAdmin.value) {
    void loadAdmin();
  }
});
</script>

<template>
  <section class="page home">
    <header class="page__head">
      <p class="page__kicker">{{ roleText }}端 · {{ dateText }}</p>
      <h1 class="page__title">{{ title }}</h1>
      <p class="page__lede">{{ guide }}</p>
    </header>

    <!-- 学生：今天要完成 -->
    <template v-if="isStudent">
      <div class="grid-2">
        <section class="panel panel--main">
          <div class="panel__head">
            <h2 class="panel__title">今天要完成</h2>
            <router-link class="panel__more" to="/teaching/student">全部作业</router-link>
          </div>
          <p v-if="studentLoading" class="state">正在获取本人作业…</p>
          <p v-else-if="studentError" class="state">
            {{ studentError }}
            <button type="button" class="link-btn" @click="loadStudent">重试</button>
          </p>
          <p v-else-if="pendingWork.length === 0" class="state">
            今天的作业都处理好了。<router-link class="inline-link" to="/teaching/student">查看已提交</router-link>
          </p>
          <ul v-else class="task-list">
            <li
              v-for="row in pendingWork"
              :key="row.batchId"
              class="task-row"
              :class="{ 'task-row--due': row.mySubmissionStatus === 'RETURNED' }"
            >
              <div class="task-row__head">
                <span class="tag" :class="statusTagClass(row)">{{ assignmentStatus(row) }}</span>
                <strong class="task-row__title">{{ row.title }}</strong>
                <span class="task-row__due">{{ shortTime(row.dueAt) }} 截止</span>
              </div>
              <p v-if="row.reviewRequiredFix" class="task-row__note">需补齐：{{ row.reviewRequiredFix }}</p>
              <router-link class="task-row__action" to="/teaching/student">
                {{ row.mySubmissionStatus === 'RETURNED' ? '查看修改要求' : row.mySubmissionStatus ? '看回执' : '去提交' }}
              </router-link>
            </li>
          </ul>
          <p v-if="progress" class="panel__foot">
            课程{{ progress.learned ? '已学（已确认）' : '已学：教师尚未确认' }}
          </p>
        </section>

        <section class="panel">
          <div class="panel__head">
            <h2 class="panel__title">老师留了反馈</h2>
            <span v-if="latestReview" class="panel__hint">{{ shortTime(latestReview.reviewedAt) }}</span>
          </div>
          <p v-if="studentLoading" class="state">正在获取…</p>
          <template v-else-if="latestReview">
            <blockquote class="note note--quote">{{ latestReview.reviewComment }}</blockquote>
            <p class="note__sign">任课教师 · 写给 V{{ latestReview.myVersionNo ?? 1 }}</p>
            <p v-if="latestReview.reviewRequiredFix" class="note__fix">需补齐：{{ latestReview.reviewRequiredFix }}</p>
            <p v-if="daysAgo(latestReview.reviewedAt) > 0" class="panel__hint">退回已 {{ daysAgo(latestReview.reviewedAt) }} 天</p>
            <router-link class="btn btn--small" to="/teaching/student">去补交</router-link>
          </template>
          <p v-else class="state">暂时没有新的反馈。</p>
        </section>
      </div>

      <div class="grid-2">
        <section class="panel">
          <div class="panel__head"><h2 class="panel__title">本周小结</h2></div>
          <p v-if="progress" class="state">
            课程{{ progress.learned ? '已学（已确认）' : '已学：教师尚未确认' }}；{{
              pendingWork.length > 0 ? `今天还有 ${pendingWork.length} 项要做` : '今天的作业都处理好了'
            }}。
          </p>
          <p v-else class="state">开始完成本班作业后，这里会显示本周进度。</p>
        </section>

        <section v-if="groups.length > 0" class="panel">
          <div class="panel__head"><h2 class="panel__title">我的入口</h2></div>
          <div class="entries">
            <router-link v-for="item in groups.flatMap((group) => group.items)" :key="item.id" class="entry" :to="item.path ?? '/'">
              {{ item.name }}
            </router-link>
          </div>
        </section>
      </div>
    </template>

    <!-- 教师：今日教学 -->
    <template v-else-if="isTeacher">
      <div class="grid-2">
        <section class="panel panel--main">
          <div class="panel__head">
            <h2 class="panel__title">待我批改</h2>
            <router-link class="panel__more" to="/teaching/teacher">查看全部</router-link>
          </div>
          <p v-if="teacherLoading" class="state">正在获取待批队列…</p>
          <p v-else-if="batchError" class="state">
            {{ batchError }}
            <button type="button" class="link-btn" @click="loadTeacher">重试</button>
          </p>
          <p v-else-if="waitingBatches.length === 0" class="state">当前没有待批作业。</p>
          <ul v-else class="task-list">
            <li v-for="batch in waitingBatches" :key="batch.batchId" class="task-row">
              <div class="task-row__head">
                <span class="tag tag--warn">待审 {{ batch.pendingCount }} 份</span>
                <strong class="task-row__title">{{ batch.title }}</strong>
              </div>
              <p class="task-row__meta">
                截止 {{ shortTime(batch.dueAt) }}
                <span v-if="hoursLate(batch.dueAt) > 0" class="task-row__late">已逾期 {{ hoursLate(batch.dueAt) }} 小时</span>
              </p>
              <router-link class="task-row__action" to="/teaching/teacher">继续批改</router-link>
            </li>
          </ul>
          <p v-if="!teacherLoading && !batchError" class="panel__foot">本轮共 {{ pendingTotal }} 份待批</p>
        </section>

        <section class="panel">
          <div class="panel__head">
            <h2 class="panel__title">课堂问题</h2>
            <router-link class="panel__more" to="/teaching/questions">全部</router-link>
          </div>
          <p v-if="teacherLoading" class="state">正在获取课堂疑问…</p>
          <p v-else-if="questionError" class="state">
            {{ questionError }}
            <button type="button" class="link-btn" @click="loadTeacher">重试</button>
          </p>
          <p v-else-if="openQuestions.length === 0" class="state">暂无待反馈的疑问。</p>
          <ul v-else class="task-list">
            <li v-for="question in openQuestions" :key="question.questionId" class="task-row">
              <blockquote class="note note--quote note--compact">{{ question.content }}</blockquote>
              <p class="task-row__meta">
                {{ question.studentName ?? '学生' }} · {{ question.knowledgePoint ?? question.className ?? '课堂疑问' }}
              </p>
              <router-link class="task-row__action" to="/teaching/questions">写反馈</router-link>
            </li>
          </ul>
        </section>
      </div>

      <section v-if="groups.length > 0" class="panel">
        <div class="panel__head"><h2 class="panel__title">教学入口</h2></div>
        <div class="entries">
          <router-link v-for="item in groups.flatMap((group) => group.items)" :key="item.id" class="entry" :to="item.path ?? '/'">
            {{ item.name }}
          </router-link>
        </div>
      </section>
    </template>

    <!-- 管理员：例外处理 -->
    <template v-else>
      <div class="grid-2">
        <section class="panel panel--main">
          <div class="panel__head">
            <h2 class="panel__title">待处理</h2>
            <router-link class="panel__more" to="/platform/messages">消息中心</router-link>
          </div>
          <p v-if="adminLoading" class="state">正在获取待办…</p>
          <p v-else-if="adminError" class="state">
            {{ adminError }}
            <button type="button" class="link-btn" @click="loadAdmin">重试</button>
          </p>
          <p v-else-if="todos.length === 0" class="state">暂无待办事项。</p>
          <ul v-else class="task-list">
            <li v-for="todo in todos.slice(0, 6)" :key="todo.messageId" class="task-row">
              <div class="task-row__head">
                <strong class="task-row__title">{{ todo.title }}</strong>
                <span class="task-row__due">{{ shortTime(todo.createdAt) }}</span>
              </div>
              <p v-if="todo.content" class="task-row__meta">{{ todo.content }}</p>
              <router-link class="task-row__action" :to="todo.actionPath ?? '/platform/messages'">查看原事项</router-link>
            </li>
          </ul>
        </section>

        <section class="panel">
          <div class="panel__head"><h2 class="panel__title">常用入口</h2></div>
          <div v-for="group in groups" :key="group.key" class="entry-group">
            <p class="entry-group__label">{{ group.label }}</p>
            <div class="entries">
              <router-link v-for="item in group.items" :key="item.id" class="entry" :to="item.path ?? '/'">
                {{ item.name }}
              </router-link>
            </div>
          </div>
          <p v-if="groups.length === 0" class="state">当前身份暂无可用菜单，请联系管理员分配。</p>
        </section>
      </div>
    </template>
  </section>
</template>

<style scoped>
.home {
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.panel--main {
  border-top: 2px solid var(--zx-brand);
}

.state {
  margin: 4px 0;
  color: var(--zx-soft);
  font-size: 13px;
  line-height: 1.8;
}

.inline-link,
.link-btn {
  color: var(--zx-brand);
  text-decoration: none;
}

.link-btn {
  border: 0;
  background: transparent;
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.task-list {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}

.task-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 0;
  border-bottom: 1px solid var(--zx-line);
}

.task-row:last-child {
  border-bottom: 0;
}

.task-row--due {
  border-left: 2px solid var(--zx-danger);
  padding-left: 10px;
}

.task-row__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.task-row__title {
  font-size: 14px;
  font-weight: 600;
}

.task-row__due {
  margin-left: auto;
  color: var(--zx-soft);
  font-size: 12px;
  white-space: nowrap;
}

.task-row__meta {
  margin: 0;
  color: var(--zx-soft);
  font-size: 12.5px;
}

.task-row__late {
  color: var(--zx-due);
}

.task-row__note {
  margin: 0;
  color: var(--zx-due);
  font-size: 12.5px;
}

.task-row__action {
  align-self: flex-start;
  color: var(--zx-brand);
  font-size: 12.5px;
  font-weight: 600;
  text-decoration: none;
}

.task-row__action:hover {
  text-decoration: underline;
}

.note {
  margin: 0;
  padding: 10px 14px;
  border-left: 2px solid var(--zx-brand);
  background: var(--zx-tint);
  color: var(--zx-ink);
  font-size: 14px;
  line-height: 1.8;
}

.note--compact {
  font-size: 13px;
}

.note__sign {
  margin: 8px 0 0;
  color: var(--zx-soft);
  font-size: 12px;
}

.note__fix {
  margin: 4px 0 0;
  color: var(--zx-due);
  font-size: 12.5px;
}

.entries {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.entry {
  padding: 6px 12px;
  border: 1px solid var(--zx-line-strong);
  border-radius: 999px;
  color: var(--zx-soft);
  font-size: 12.5px;
  text-decoration: none;
}

.entry:hover {
  border-color: var(--zx-brand);
  color: var(--zx-brand);
}

.entry-group {
  margin-bottom: 12px;
}

.entry-group__label {
  margin: 0 0 6px;
  color: var(--zx-soft);
  font-size: 11px;
  letter-spacing: 0.1em;
}

@media (max-width: 900px) {
  .grid-2 {
    grid-template-columns: 1fr;
  }
}
</style>
