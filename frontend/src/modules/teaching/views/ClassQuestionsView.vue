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
  <section class="question-page">
    <header class="page-head">
      <div>
        <h2>课堂疑问</h2>
        <p class="page-sub">
          疑问只供本人、负责老师及授权管理者查阅；评教关闭时仍可记录。课程版本与场次随疑问保留，备课可返回原课。
        </p>
      </div>
    </header>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="hint" />
    <el-alert v-if="notice" :title="notice" type="success" show-icon :closable="false" class="hint" />

    <template v-if="isStudent">
      <div class="form-card">
        <h3>记录新的疑问</h3>
        <el-form label-width="110px">
          <el-form-item label="课程版本">
            <el-input v-model="askForm.courseVersionId" placeholder="如 4001，可空（默认当前班级课程）" style="width: 300px" />
          </el-form-item>
          <el-form-item label="场次编号">
            <el-input v-model="askForm.sessionId" placeholder="如 5001，可空（课中提问时填写）" style="width: 300px" />
          </el-form-item>
          <el-form-item label="知识点">
            <el-input v-model="askForm.knowledgePoint" placeholder="如 事务隔离，可空" style="width: 300px" />
          </el-form-item>
          <el-form-item label="疑问内容">
            <el-input
              v-model="askForm.content"
              type="textarea"
              :rows="3"
              data-test="question-content"
              placeholder="写下课中或课后没有弄懂的问题"
            />
          </el-form-item>
        </el-form>
        <el-button type="primary" data-test="submit-question" @click="submitQuestion">提交疑问</el-button>
      </div>

      <div class="block" data-test="my-question-list">
        <h3>我的疑问</h3>
        <p v-if="myQuestions.length === 0" class="empty">暂无疑问</p>
        <div v-for="question in myQuestions" :key="question.questionId" class="question-card">
          <div class="question-head">
            <el-tag size="small" :type="question.status === 'FOLLOWED' ? 'success' : 'warning'">
              {{ statusLabel(question.status) }}
            </el-tag>
            <span class="empty">{{ question.createdAt }}</span>
            <span v-if="question.knowledgePoint" class="empty">知识点：{{ question.knowledgePoint }}</span>
            <span v-if="question.sessionId" class="empty">场次：{{ question.sessionId }}</span>
          </div>
          <p class="question-content">{{ question.content }}</p>
          <div v-for="followup in question.followups" :key="followup.followupId" class="followup-row">
            <el-tag size="small" type="info">{{ followup.teacherName ?? followup.teacherId }} 跟进</el-tag>
            <span>{{ followup.content }}</span>
            <span class="empty">{{ followup.createdAt }}</span>
          </div>
        </div>
      </div>
    </template>

    <template v-else>
      <div class="form-card">
        <el-form label-width="80px" class="inline-form">
          <el-form-item label="班级">
            <el-select v-model="selectedClassId" placeholder="选择班级" style="width: 200px" clearable>
              <el-option v-if="isAdmin" label="全部班级" value="" />
              <el-option v-for="item in classes" :key="item.classId" :label="item.name" :value="item.classId" />
            </el-select>
          </el-form-item>
          <el-form-item label="课程">
            <el-input v-model="filters.courseVersionId" placeholder="课程版本，可空" style="width: 160px" />
          </el-form-item>
          <el-form-item label="场次">
            <el-input v-model="filters.sessionId" placeholder="场次编号，可空" style="width: 160px" />
          </el-form-item>
          <el-form-item label="状态">
            <el-select v-model="filters.status" placeholder="全部" style="width: 130px" clearable>
              <el-option label="待跟进" value="OPEN" />
              <el-option label="已跟进" value="FOLLOWED" />
            </el-select>
          </el-form-item>
          <el-button type="primary" :loading="loading" data-test="load-questions" @click="loadQuestions">查询</el-button>
        </el-form>
      </div>

      <el-table :data="questions" size="small" data-test="question-table" @row-click="choose">
        <el-table-column prop="className" label="班级" width="120" />
        <el-table-column prop="studentName" label="学生" width="120" />
        <el-table-column prop="content" label="疑问" />
        <el-table-column prop="knowledgePoint" label="知识点" width="140" />
        <el-table-column prop="sessionId" label="场次" width="90" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'FOLLOWED' ? 'success' : 'warning'">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="createdAt" label="提问时间" width="220" />
      </el-table>
      <p v-if="questions.length === 0" class="empty">该范围内暂无课堂疑问</p>

      <div v-if="selectedQuestion" class="block" data-test="question-detail">
        <h3>{{ selectedQuestion.studentName }} 的疑问</h3>
        <p class="question-content">{{ selectedQuestion.content }}</p>
        <p class="empty">
          课程版本：{{ selectedQuestion.courseVersionId ?? '未指定' }} · 场次：{{ selectedQuestion.sessionId ?? '未指定' }}
        </p>
        <div data-test="followup-list">
          <p v-if="selectedQuestion.followups.length === 0" class="empty">暂无跟进意见</p>
          <div v-for="followup in selectedQuestion.followups" :key="followup.followupId" class="followup-row">
            <el-tag size="small" type="info">{{ followup.teacherName ?? followup.teacherId }}</el-tag>
            <span>{{ followup.content }}</span>
            <span class="empty">{{ followup.createdAt }}</span>
          </div>
        </div>
        <el-input
          v-if="!isAdmin"
          v-model="replyContent"
          type="textarea"
          :rows="2"
          data-test="followup-content"
          placeholder="记录跟进意见；学生本人可查看，备课可据此返回原课"
        />
        <el-button
          v-if="!isAdmin"
          type="primary"
          class="inline-action"
          data-test="submit-followup"
          @click="submitFollowup"
        >
          记录跟进
        </el-button>
      </div>
    </template>
  </section>
</template>

<style scoped>
.question-page {
  max-width: 1080px;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.page-sub {
  margin: 4px 0 0;
  color: var(--zx-soft);
  font-size: 13px;
}

.hint {
  margin: 12px 0;
}

.form-card {
  padding: 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
  margin-top: 16px;
}

.inline-form {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 8px;
}

.block {
  margin-top: 24px;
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

.empty {
  color: var(--zx-soft);
  font-size: 13px;
}
</style>
