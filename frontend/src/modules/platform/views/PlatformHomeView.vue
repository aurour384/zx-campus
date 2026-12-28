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
  if (row.mySubmissionStatus === 'RETURNED') return 'tag--alert';
  if (row.mySubmissionStatus === 'PASSED') return 'tag--ok';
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
  <section class="today">
    <header class="today__head">
      <p class="today__date">{{ dateText }} · {{ roleText }}端</p>
      <h1 class="today__title">{{ title }}</h1>
      <p class="today__guide">{{ guide }}</p>
    </header>

    <!-- 学生：本周学习 -->
    <template v-if="isStudent">
      <div class="grid">
        <section class="card">
          <div class="card__head">
            <h2>先处理</h2>
            <router-link class="card__more" to="/teaching/student">全部</router-link>
          </div>
          <p v-if="studentLoading" class="card__state">正在获取本人作业…</p>
          <p v-else-if="studentError" class="card__state">
            {{ studentError }}
            <button type="button" class="text-button" @click="loadStudent">重试</button>
          </p>
          <p v-else-if="pendingWork.length === 0" class="card__state">
            今天的作业都处理好了。<router-link to="/teaching/student">查看已提交</router-link>
          </p>
          <ul v-else class="todo">
            <li v-for="row in pendingWork" :key="row.batchId" class="todo__row" :class="{ 'todo__row--returned': row.mySubmissionStatus === 'RETURNED' }">
              <div class="todo__head">
                <span class="tag" :class="statusTagClass(row)">{{ assignmentStatus(row) }}</span>
                <strong class="todo__title">{{ row.title }}</strong>
                <span class="todo__due">{{ shortTime(row.dueAt) }} 截止</span>
              </div>
              <p v-if="row.reviewRequiredFix" class="todo__fix">需补齐：{{ row.reviewRequiredFix }}</p>
              <router-link class="todo__action" to="/teaching/student">
                {{ row.mySubmissionStatus === 'RETURNED' ? '查看修改要求' : row.mySubmissionStatus ? '看回执' : '去提交' }}
              </router-link>
            </li>
          </ul>
          <p v-if="progress" class="card__foot">
            课程{{ progress.learned ? '已学（已确认）' : '已学：教师尚未确认' }}
          </p>
        </section>

        <section class="card">
          <div class="card__head">
            <h2>最近批注</h2>
            <span v-if="latestReview" class="card__hint">{{ shortTime(latestReview.reviewedAt) }}</span>
          </div>
          <p v-if="studentLoading" class="card__state">正在获取…</p>
          <template v-else-if="latestReview">
            <blockquote class="annotation">
              {{ latestReview.reviewComment }}
            </blockquote>
            <p class="annotation__sign">
              任课教师 · 写给 V{{ latestReview.myVersionNo ?? 1 }}
            </p>
            <p v-if="latestReview.reviewRequiredFix" class="annotation__fix">
              需补齐：{{ latestReview.reviewRequiredFix }}
            </p>
            <p v-if="daysAgo(latestReview.reviewedAt) > 0" class="card__hint">
              退回已 {{ daysAgo(latestReview.reviewedAt) }} 天
            </p>
            <router-link class="card__action" to="/teaching/student">去补交</router-link>
          </template>
          <p v-else class="card__state">暂时没有新的批注。</p>
        </section>
      </div>

      <section v-if="groups.length > 0" class="card">
        <div class="card__head">
          <h2>继续学习</h2>
        </div>
        <div class="entries">
          <router-link v-for="item in groups.flatMap((group) => group.items)" :key="item.id" class="entry" :to="item.path ?? '/'">
            {{ item.name }}
          </router-link>
        </div>
      </section>
    </template>

    <!-- 教师：今日教学 -->
    <template v-else-if="isTeacher">
      <div class="grid">
        <section class="card">
          <div class="card__head">
            <h2>待我批改</h2>
            <router-link class="card__more" to="/teaching/teacher">查看全部</router-link>
          </div>
          <p v-if="teacherLoading" class="card__state">正在获取待批队列…</p>
          <p v-else-if="batchError" class="card__state">
            {{ batchError }}
            <button type="button" class="text-button" @click="loadTeacher">重试</button>
          </p>
          <p v-else-if="waitingBatches.length === 0" class="card__state">当前没有待批作业。</p>
          <ul v-else class="todo">
            <li v-for="batch in waitingBatches" :key="batch.batchId" class="todo__row">
              <div class="todo__head">
                <span class="tag tag--warn">待审 {{ batch.pendingCount }} 份</span>
                <strong class="todo__title">{{ batch.title }}</strong>
              </div>
              <p class="todo__meta">
                截止 {{ shortTime(batch.dueAt) }}
                <span v-if="hoursLate(batch.dueAt) > 0" class="todo__late">已逾期 {{ hoursLate(batch.dueAt) }} 小时</span>
              </p>
              <router-link class="todo__action" to="/teaching/teacher">继续批改</router-link>
            </li>
          </ul>
          <p v-if="!teacherLoading && !batchError" class="card__foot">本轮共 {{ pendingTotal }} 份待批</p>
        </section>

        <section class="card">
          <div class="card__head">
            <h2>待跟进</h2>
            <router-link class="card__more" to="/teaching/questions">全部</router-link>
          </div>
          <p v-if="teacherLoading" class="card__state">正在获取课堂疑问…</p>
          <p v-else-if="questionError" class="card__state">
            {{ questionError }}
            <button type="button" class="text-button" @click="loadTeacher">重试</button>
          </p>
          <p v-else-if="openQuestions.length === 0" class="card__state">暂无待反馈的疑问。</p>
          <ul v-else class="todo">
            <li v-for="question in openQuestions" :key="question.questionId" class="todo__row">
              <blockquote class="annotation annotation--compact">{{ question.content }}</blockquote>
              <p class="todo__meta">
                {{ question.studentName ?? '学生' }} · {{ question.knowledgePoint ?? question.className ?? '课堂疑问' }}
              </p>
              <router-link class="todo__action" to="/teaching/questions">写反馈</router-link>
            </li>
          </ul>
        </section>
      </div>

      <section v-if="groups.length > 0" class="card">
        <div class="card__head">
          <h2>教学入口</h2>
        </div>
        <div class="entries">
          <router-link v-for="item in groups.flatMap((group) => group.items)" :key="item.id" class="entry" :to="item.path ?? '/'">
            {{ item.name }}
          </router-link>
        </div>
      </section>
    </template>

    <!-- 管理员：例外处理 -->
    <template v-else>
      <div class="grid grid--admin">
        <section class="card">
          <div class="card__head">
            <h2>待处理</h2>
            <router-link class="card__more" to="/platform/messages">消息中心</router-link>
          </div>
          <p v-if="adminLoading" class="card__state">正在获取待办…</p>
          <p v-else-if="adminError" class="card__state">
            {{ adminError }}
            <button type="button" class="text-button" @click="loadAdmin">重试</button>
          </p>
          <p v-else-if="todos.length === 0" class="card__state">暂无待办事项。</p>
          <ul v-else class="todo">
            <li v-for="todo in todos.slice(0, 6)" :key="todo.messageId" class="todo__row">
              <div class="todo__head">
                <strong class="todo__title">{{ todo.title }}</strong>
                <span class="todo__due">{{ shortTime(todo.createdAt) }}</span>
              </div>
              <p v-if="todo.content" class="todo__meta">{{ todo.content }}</p>
              <router-link class="todo__action" :to="todo.actionPath ?? '/platform/messages'">查看原事项</router-link>
            </li>
          </ul>
        </section>

        <section class="card">
          <div class="card__head">
            <h2>常用入口</h2>
          </div>
          <div v-for="group in groups" :key="group.key" class="entry-group">
            <p class="entry-group__label">{{ group.label }}</p>
            <div class="entries">
              <router-link v-for="item in group.items" :key="item.id" class="entry" :to="item.path ?? '/'">
                {{ item.name }}
              </router-link>
            </div>
          </div>
          <p v-if="groups.length === 0" class="card__state">当前身份暂无可用菜单，请联系管理员分配。</p>
        </section>
      </div>
    </template>
  </section>
</template>

<style scoped>
.today {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.today__head {
  padding-bottom: 14px;
  border-bottom: 1px solid var(--zx-line);
}

.today__date {
  margin: 0;
  color: var(--zx-soft);
  font-size: 13px;
}

.today__title {
  margin: 4px 0 6px;
  font-family: var(--zx-serif);
  font-size: 30px;
  font-weight: 600;
  line-height: 42px;
}

.today__guide {
  margin: 0;
  color: var(--zx-soft);
}

.grid {
  display: grid;
  grid-template-columns: 1.4fr 1fr;
  gap: 16px;
  align-items: start;
}

.grid--admin {
  grid-template-columns: 1fr 1.2fr;
}

.card {
  padding: 16px 18px 18px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-card);
  background: var(--zx-paper);
}

.card__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.card__head h2 {
  margin: 0;
  font-family: var(--zx-serif);
  font-size: 18px;
  font-weight: 600;
  line-height: 28px;
}

.card__more,
.card__action {
  color: var(--zx-brand);
  font-size: 13px;
  text-decoration: none;
}

.card__more:hover,
.card__action:hover {
  text-decoration: underline;
}

.card__hint {
  color: var(--zx-soft);
  font-size: 12px;
}

.card__state {
  margin: 0;
  padding: 10px 0 6px;
  color: var(--zx-soft);
  font-size: 13px;
}

.card__state a {
  color: var(--zx-brand);
}

.card__foot {
  margin: 12px 0 0;
  padding-top: 10px;
  border-top: 1px dashed var(--zx-line);
  color: var(--zx-soft);
  font-size: 12px;
}

.card__action {
  display: inline-block;
  margin-top: 12px;
  font-weight: 600;
}

.todo {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.todo__row {
  padding: 10px 0 10px 12px;
  border-left: 2px solid var(--zx-line);
}

.todo__row + .todo__row {
  border-top: 1px dashed var(--zx-line);
}

.todo__row--returned {
  border-left-color: var(--zx-annotation);
  background: linear-gradient(90deg, var(--zx-annotation-bg) 0%, transparent 42%);
}

.todo__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.todo__title {
  color: var(--zx-ink);
  font-size: 15px;
  font-weight: 600;
}

.todo__due {
  margin-left: auto;
  color: var(--zx-due);
  font-size: 12px;
  white-space: nowrap;
}

.todo__meta {
  margin: 6px 0 0;
  color: var(--zx-soft);
  font-size: 12px;
}

.todo__late {
  margin-left: 8px;
  color: var(--zx-annotation);
}

.todo__fix {
  margin: 6px 0 0;
  color: var(--zx-annotation);
  font-size: 13px;
}

.todo__action {
  display: inline-block;
  margin-top: 8px;
  color: var(--zx-brand);
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}

.todo__action:hover {
  text-decoration: underline;
}

.annotation {
  margin: 0;
  padding: 8px 12px;
  border-left: 2px solid var(--zx-annotation);
  background: var(--zx-annotation-bg);
  color: var(--zx-ink);
  font-size: 14px;
  line-height: 26px;
  white-space: pre-wrap;
}

.annotation--compact {
  display: -webkit-box;
  overflow: hidden;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  font-size: 13px;
  line-height: 22px;
}

.annotation__sign {
  margin: 8px 0 0;
  color: var(--zx-annotation);
  font-size: 12px;
}

.annotation__fix {
  margin: 6px 0 0;
  color: var(--zx-ink);
  font-size: 13px;
}

.entries {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.entry {
  padding: 6px 12px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-brand);
  font-size: 13px;
  text-decoration: none;
}

.entry:hover {
  border-color: var(--zx-brand);
  background: var(--zx-tint);
}

.entry-group + .entry-group {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px dashed var(--zx-line);
}

.entry-group__label {
  margin: 0 0 6px;
  color: var(--zx-soft);
  font-size: 12px;
  letter-spacing: 0.06em;
}

.text-button {
  padding: 0 4px;
  border: 0;
  background: transparent;
  color: var(--zx-brand);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  text-decoration: underline;
}

@media (max-width: 1023px) {
  .grid,
  .grid--admin {
    grid-template-columns: 1fr;
  }

  .today__title {
    font-size: 26px;
    line-height: 36px;
  }
}
</style>
