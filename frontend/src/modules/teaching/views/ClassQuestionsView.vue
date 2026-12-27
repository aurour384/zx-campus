<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { fetchClasses } from '@/modules/academic/api/directory';
import type { ClassView } from '@/modules/academic/types';
import { useAuthStore } from '@/modules/platform/stores/auth';
import { askQuestion, fetchClassQuestions, fetchMyQuestions, followUpQuestion } from '../api/teaching';
import type { ClassQuestionView } from '../types';

const auth = useAuthStore();
const isStudent = computed(() => auth.user?.activeRole === 'STUDENT');
const isAdmin = computed(() => auth.user?.activeRole === 'ADMIN');

const error = ref('');
const notice = ref('');
const loading = ref(false);

const myQuestions = ref<ClassQuestionView[]>([]);
const askForm = reactive({ courseVersionId: '', sessionId: '', knowledgePoint: '', content: '' });

const questions = ref<ClassQuestionView[]>([]);
const classes = ref<ClassView[]>([]);
const selectedClassId = ref('');
const filters = reactive({ courseVersionId: '', sessionId: '', status: '' });
const selectedQuestion = ref<ClassQuestionView | null>(null);
const replyContent = ref('');

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: string): string {
  return status === 'FOLLOWED' ? '已跟进' : '待跟进';
}

async function loadMine(): Promise<void> {
  try {
    myQuestions.value = await fetchMyQuestions();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function submitQuestion(): Promise<void> {
  error.value = '';
  notice.value = '';
  if (!askForm.content.trim()) {
    error.value = '请先填写疑问内容';
    return;
  }
  try {
    await askQuestion({
      courseVersionId: askForm.courseVersionId.trim() || undefined,
      sessionId: askForm.sessionId.trim() || undefined,
      knowledgePoint: askForm.knowledgePoint.trim() || undefined,
      content: askForm.content.trim(),
    });
    notice.value = '疑问已记录；评教是否开启不影响疑问的提交与查看';
    askForm.content = '';
    askForm.knowledgePoint = '';
    await loadMine();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function loadClasses(): Promise<void> {
  classes.value = await fetchClasses();
  if (!selectedClassId.value && classes.value.length > 0) {
    selectedClassId.value = classes.value[0].classId;
  }
}

async function loadQuestions(): Promise<void> {
  error.value = '';
  loading.value = true;
  try {
    questions.value = await fetchClassQuestions({
      classId: selectedClassId.value || undefined,
      courseVersionId: filters.courseVersionId.trim() || undefined,
      sessionId: filters.sessionId.trim() || undefined,
      status: filters.status || undefined,
    });
    selectedQuestion.value = null;
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

function choose(question: ClassQuestionView): void {
  selectedQuestion.value = question;
  replyContent.value = '';
}

async function submitFollowup(): Promise<void> {
  if (!selectedQuestion.value) return;
  error.value = '';
  notice.value = '';
  if (!replyContent.value.trim()) {
    error.value = '请填写跟进意见';
    return;
  }
  try {
    selectedQuestion.value = await followUpQuestion(
      selectedQuestion.value.questionId,
      replyContent.value.trim(),
    );
    notice.value = '跟进意见已记录，学生可在本人疑问中查看';
    replyContent.value = '';
    await loadQuestions();
    selectedQuestion.value = questions.value.find(
      (item) => item.questionId === selectedQuestion.value?.questionId,
    ) ?? selectedQuestion.value;
  } catch (err) {
    error.value = messageOf(err);
  }
}

onMounted(async () => {
  if (isStudent.value) {
    await loadMine();
    return;
  }
  try {
    await loadClasses();
    await loadQuestions();
  } catch (err) {
    error.value = messageOf(err);
  }
});
</script>

<template>
  <div class="page">
    <header class="page__head">
      <h1 class="page__title">课堂疑问</h1>
      <p class="page__lede">
        疑问只供本人、负责老师及授权管理者查阅；评教关闭时仍可记录。课程版本与场次随疑问保留，备课可返回原课。
      </p>
    </header>

    <div v-if="error" class="banner banner--error" role="alert">{{ error }}</div>
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>

    <template v-if="isStudent">
      <section class="panel">
        <h2>记录新的疑问</h2>
        <form class="paper-form" @submit.prevent="submitQuestion">
          <div class="field-row">
            <label class="field">
              <span class="field__label">课程版本</span>
              <input v-model="askForm.courseVersionId" placeholder="如 4001，可空（默认当前班级课程）" />
            </label>
            <label class="field">
              <span class="field__label">场次编号</span>
              <input v-model="askForm.sessionId" placeholder="如 5001，可空（课中提问时填写）" />
            </label>
            <label class="field">
              <span class="field__label">知识点</span>
              <input v-model="askForm.knowledgePoint" placeholder="如 事务隔离，可空" />
            </label>
          </div>
          <label class="field">
            <span class="field__label">疑问内容</span>
            <textarea
              v-model="askForm.content"
              rows="3"
              data-test="question-content"
              placeholder="写下课中或课后没有弄懂的问题"
            ></textarea>
          </label>
          <button type="submit" class="btn btn--primary" data-test="submit-question">提交疑问</button>
        </form>
      </section>

      <section class="panel" data-test="my-question-list">
        <h2>我的疑问</h2>
        <p v-if="myQuestions.length === 0" class="empty">暂无疑问。</p>
        <div v-for="question in myQuestions" :key="question.questionId" class="question-card">
          <div class="question-head">
            <span class="tag" :class="question.status === 'FOLLOWED' ? 'tag--ok' : 'tag--warn'">{{ statusLabel(question.status) }}</span>
            <span class="empty">{{ question.createdAt }}</span>
            <span v-if="question.knowledgePoint" class="empty">知识点：{{ question.knowledgePoint }}</span>
            <span v-if="question.sessionId" class="empty">场次：{{ question.sessionId }}</span>
          </div>
          <p class="question-content">{{ question.content }}</p>
          <div v-for="followup in question.followups" :key="followup.followupId" class="followup-row">
            <span class="tag">{{ followup.teacherName ?? followup.teacherId }} 跟进</span>
            <span>{{ followup.content }}</span>
            <span class="empty">{{ followup.createdAt }}</span>
          </div>
        </div>
      </section>
    </template>

    <template v-else>
      <section class="panel">
        <form class="filter-form" @submit.prevent="loadQuestions">
          <label class="field">
            <span class="field__label">班级</span>
            <select v-model="selectedClassId">
              <option v-if="isAdmin" value="">全部班级</option>
              <option v-for="item in classes" :key="item.classId" :value="item.classId">{{ item.name }}</option>
            </select>
          </label>
          <label class="field">
            <span class="field__label">课程</span>
            <input v-model="filters.courseVersionId" placeholder="课程版本，可空" />
          </label>
          <label class="field">
            <span class="field__label">场次</span>
            <input v-model="filters.sessionId" placeholder="场次编号，可空" />
          </label>
          <label class="field">
            <span class="field__label">状态</span>
            <select v-model="filters.status">
              <option value="">全部</option>
              <option value="OPEN">待跟进</option>
              <option value="FOLLOWED">已跟进</option>
            </select>
          </label>
          <button type="submit" class="btn btn--primary" :disabled="loading" data-test="load-questions">查询</button>
        </form>
      </section>

      <section class="panel">
        <table v-if="questions.length > 0" class="data-table" data-test="question-table">
          <thead>
            <tr>
              <th>班级</th>
              <th>学生</th>
              <th>疑问</th>
              <th>知识点</th>
              <th>场次</th>
              <th>状态</th>
              <th>提问时间</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in questions" :key="row.questionId" class="clickable" @click="choose(row)">
              <td>{{ row.className }}</td>
              <td>{{ row.studentName }}</td>
              <td>{{ row.content }}</td>
              <td>{{ row.knowledgePoint ?? '—' }}</td>
              <td class="mono">{{ row.sessionId ?? '—' }}</td>
              <td><span class="tag" :class="row.status === 'FOLLOWED' ? 'tag--ok' : 'tag--warn'">{{ statusLabel(row.status) }}</span></td>
              <td class="mono">{{ row.createdAt }}</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty">该范围内暂无课堂疑问。</p>
      </section>

      <section v-if="selectedQuestion" class="panel" data-test="question-detail">
        <h2>{{ selectedQuestion.studentName }} 的疑问</h2>
        <p class="question-content">{{ selectedQuestion.content }}</p>
        <p class="empty">
          课程版本：{{ selectedQuestion.courseVersionId ?? '未指定' }} · 场次：{{ selectedQuestion.sessionId ?? '未指定' }}
        </p>
        <div data-test="followup-list">
          <p v-if="selectedQuestion.followups.length === 0" class="empty">暂无跟进意见。</p>
          <div v-for="followup in selectedQuestion.followups" :key="followup.followupId" class="followup-row">
            <span class="tag">{{ followup.teacherName ?? followup.teacherId }}</span>
            <span>{{ followup.content }}</span>
            <span class="empty">{{ followup.createdAt }}</span>
          </div>
        </div>
        <div v-if="!isAdmin" class="followup-form">
          <textarea
            v-model="replyContent"
            rows="2"
            data-test="followup-content"
            placeholder="记录跟进意见；学生本人可查看，备课可据此返回原课"
          ></textarea>
          <button type="button" class="btn btn--primary" data-test="submit-followup" @click="submitFollowup">记录跟进</button>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.field-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 12px;
}

.filter-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 10px;
}

.question-card {
  padding: 12px 0;
  border-bottom: 1px dashed var(--zx-line);
}

.question-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.question-content {
  margin: 6px 0;
  white-space: pre-wrap;
}

.followup-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 13px;
}

.followup-form {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  margin-top: 12px;
}

.followup-form textarea {
  flex: 1;
}

.clickable {
  cursor: pointer;
}
</style>
