<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { fetchClasses, fetchRoster } from '@/modules/academic/api/directory';
import type { ClassView, StudentView } from '@/modules/academic/types';
import {
  confirmLearned,
  confirmSessionStudent,
  correctSessionRecord,
  createBatch,
  fetchBatch,
  fetchBatches,
  fetchPendingSubmissions,
  fetchSessionRecords,
  fetchSessionStudents,
  fetchStudentProgress,
  fetchSubmissionDetail,
  patchBatch,
  publishBatch,
  recordSession,
  reviewSubmission,
} from '../api/teaching';
import type {
  BatchSummary,
  BatchView,
  PendingSubmissionView,
  SessionRecordView,
  SessionStudentView,
  SubmissionDetailView,
  SubmissionReviewRequest,
} from '../types';

const route = useRoute();
const router = useRouter();

type ViewKey = 'session' | 'batches' | 'queue' | 'detail';

const classes = ref<ClassView[]>([]);
const rosterStudents = ref<StudentView[]>([]);
const selectedClassId = ref('');
const view = ref<ViewKey>('session');

const error = ref('');
const notice = ref('');
const loading = ref(false);

const sessionForm = reactive({
  sessionId: '5001',
  plannedStartAt: '',
  plannedEndAt: '',
  plannedContent: '',
  actualStartAt: '',
  actualEndAt: '',
  actualContent: '',
  progressNote: '',
});
const currentRecord = ref<SessionRecordView | null>(null);
const sessionStudents = ref<Array<SessionStudentView & { learned: boolean }>>([]);
const correction = reactive({ actualContent: '', progressNote: '', reason: '' });

const batchForm = reactive({
  title: '',
  taskDescription: '',
  dueAt: '',
  scopeType: 'WHOLE_CLASS',
  receiverIds: [] as string[],
  evaluationCriteria: '',
  referenceRepoUrl: '',
  independentNote: '',
});
const batchItems = ref([
  { itemCode: 'REQ_DOC', itemName: '需求文档', itemType: 'TEXT', required: true },
  { itemCode: 'BRANCH', itemName: '个人分支地址', itemType: 'BRANCH_URL', required: true },
]);
const batches = ref<BatchSummary[]>([]);
const selectedBatch = ref<BatchView | null>(null);
const pending = ref<PendingSubmissionView[]>([]);
const pendingStatus = ref('SUBMITTED');
const dueEdit = reactive({ dueAt: '', reason: '' });
const submissionDetail = ref<SubmissionDetailView | null>(null);
const reviewing = ref(false);
const reviewForm = reactive({ comment: '', requiredFix: '' });

/** 发布成功回执：表单复位后仍然保留，直到用户离开本视图或再发一次。 */
const publishFeedback = ref<{ batchNo: string; receiver: number; title: string } | null>(null);

/** 常用评语：本机模板，插入后可继续修改；不代表服务端已保存的教师模板。 */
const commentTemplates = [
  '完成度好，结构可以再精简，注意边界情况。',
  '请补齐失败提示与重试入口，保证流程完整。',
  '分支或附件与提交说明不一致，请核对后重新提交。',
];

/** 本轮待审队列：连续批改按待审顺序切换，不把已通过或已退回的版本混入。 */
const pendingQueue = computed(() => pending.value.filter((row) => row.status === 'SUBMITTED'));

const currentQueueIndex = computed(() =>
  pendingQueue.value.findIndex((row) => row.submissionId === submissionDetail.value?.submissionId),
);

const remainingCount = computed(() => {
  const index = currentQueueIndex.value;
  return index < 0 ? pendingQueue.value.length : pendingQueue.value.length - index - 1;
});

function insertTemplate(text: string): void {
  const current = reviewForm.comment.trim();
  reviewForm.comment = current ? `${current}\n${text}` : text;
}

function queryOf(value: ViewKey, extra: Record<string, string> = {}): Record<string, string> {
  return { view: value, ...extra };
}

function goView(next: ViewKey, extra: Record<string, string> = {}): void {
  view.value = next;
  void router.replace({ query: queryOf(next, extra) });
}

function applyQuery(): void {
  const raw = typeof route.query.view === 'string' ? route.query.view : '';
  const next: ViewKey = raw === 'batches' || raw === 'queue' || raw === 'detail' ? raw : 'session';
  view.value = next;
  if (next === 'queue' && selectedBatch.value === null) {
    const batchId = typeof route.query.batchId === 'string' ? route.query.batchId : '';
    if (batchId) {
      void selectBatch(batchId);
    }
  }
  if (next === 'detail') {
    const batchId = typeof route.query.batchId === 'string' ? route.query.batchId : '';
    const submissionId = typeof route.query.submissionId === 'string' ? route.query.submissionId : '';
    if (batchId && submissionId) {
      void openSubmissionDetail(batchId, submissionId, false);
    }
  }
}

async function openNeighbor(offset: number): Promise<void> {
  const next = pendingQueue.value[currentQueueIndex.value + offset];
  if (!next) {
    return;
  }
  await openSubmission(next.submissionId);
  if (selectedBatch.value) {
    goView('detail', { batchId: selectedBatch.value.batchId, submissionId: next.submissionId });
  }
}

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadClasses(): Promise<void> {
  classes.value = await fetchClasses();
  if (!selectedClassId.value && classes.value.length > 0) {
    selectedClassId.value = classes.value[0].classId;
    await loadRoster();
  }
}

async function loadRoster(): Promise<void> {
  if (!selectedClassId.value) {
    rosterStudents.value = [];
    return;
  }
  const roster = await fetchRoster(selectedClassId.value);
  rosterStudents.value = roster.students;
  if (batchForm.scopeType === 'WHOLE_CLASS') {
    batchForm.receiverIds = roster.students.map((student) => student.studentId);
  }
}

watch(selectedClassId, async () => {
  await loadRoster();
  await loadBatches();
  if (view.value === 'queue' && selectedBatch.value) {
    await loadPending();
  }
});

watch(
  () => batchForm.scopeType,
  (scope) => {
    if (scope === 'WHOLE_CLASS') {
      batchForm.receiverIds = rosterStudents.value.map((student) => student.studentId);
    } else if (scope === 'SINGLE_STUDENT' && batchForm.receiverIds.length > 1) {
      batchForm.receiverIds = batchForm.receiverIds.slice(0, 1);
    }
  },
);

watch(view, (next) => {
  // 切到发布/待审时刷新批次列表；待审名单由 selectBatch 负责，避免重复请求覆盖空态。
  if (next === 'batches' || next === 'queue') {
    void loadBatches();
  }
});

watch(
  () => route.query,
  () => {
    applyQuery();
  },
);

async function saveSession(): Promise<void> {
  error.value = '';
  notice.value = '';
  loading.value = true;
  try {
    const record = await recordSession(sessionForm.sessionId.trim(), {
      classId: selectedClassId.value,
      plannedStartAt: sessionForm.plannedStartAt || undefined,
      plannedEndAt: sessionForm.plannedEndAt || undefined,
      plannedContent: sessionForm.plannedContent || undefined,
      actualStartAt: sessionForm.actualStartAt,
      actualEndAt: sessionForm.actualEndAt,
      actualContent: sessionForm.actualContent,
      progressNote: sessionForm.progressNote || undefined,
    });
    currentRecord.value = record;
    notice.value = `授课记录已保存（场次 ${record.sessionId}）`;
    await loadSessionStudents();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function loadSession(): Promise<void> {
  error.value = '';
  loading.value = true;
  try {
    const records = await fetchSessionRecords(sessionForm.sessionId.trim());
    currentRecord.value = records.length > 0 ? records[0] : null;
    if (currentRecord.value) {
      await loadSessionStudents();
    } else {
      sessionStudents.value = [];
      notice.value = '该场次暂无实际授课记录';
    }
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function loadSessionStudents(): Promise<void> {
  if (!currentRecord.value) return;
  const students = await fetchSessionStudents(currentRecord.value.recordId);
  const progress = await Promise.all(
    students.map(async (student) => {
      try {
        const view = await fetchStudentProgress(student.studentId);
        return { ...student, learned: view.learned };
      } catch {
        return { ...student, learned: false };
      }
    }),
  );
  sessionStudents.value = progress;
}

async function markSessionCompleted(studentId: string): Promise<void> {
  if (!currentRecord.value) return;
  error.value = '';
  try {
    await confirmSessionStudent(currentRecord.value.recordId, studentId);
    await loadSessionStudents();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function markLearned(studentId: string): Promise<void> {
  error.value = '';
  try {
    await confirmLearned(studentId, selectedClassId.value, true);
    await loadSessionStudents();
    notice.value = '已由负责老师确认课程已学，仅该学生进度变化';
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function saveCorrection(): Promise<void> {
  if (!currentRecord.value) return;
  error.value = '';
  try {
    currentRecord.value = await correctSessionRecord(currentRecord.value.recordId, {
      actualContent: correction.actualContent || undefined,
      progressNote: correction.progressNote || undefined,
      reason: correction.reason,
    });
    notice.value = '更正已保存，原值、原因与处理人已记入更正日志';
    await loadSessionStudents();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function createAndPublish(): Promise<void> {
  error.value = '';
  notice.value = '';
  publishFeedback.value = null;
  loading.value = true;
  try {
    const created = await createBatch({
      classId: selectedClassId.value,
      title: batchForm.title.trim(),
      taskDescription: batchForm.taskDescription.trim(),
      evaluationCriteria: batchForm.evaluationCriteria || undefined,
      referenceRepoUrl: batchForm.referenceRepoUrl || undefined,
      independentNote: batchForm.independentNote || undefined,
      scopeType: batchForm.scopeType,
      dueAt: batchForm.dueAt,
      items: batchItems.value.map((item, index) => ({ ...item, sortNo: index })),
      receiverStudentIds: batchForm.receiverIds,
    });
    const published = await publishBatch(created.batchId);
    notice.value = '';
    publishFeedback.value = {
      batchNo: created.batchNo,
      receiver: published.receiverCount,
      title: created.title,
    };
    batchForm.title = '';
    batchForm.taskDescription = '';
    batchForm.receiverIds = rosterStudents.value.map((student) => student.studentId);
    await loadBatches();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function loadBatches(): Promise<void> {
  if (!selectedClassId.value) return;
  try {
    batches.value = await fetchBatches(selectedClassId.value);
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function selectBatch(batchId: string, sync = true): Promise<void> {
  error.value = '';
  try {
    selectedBatch.value = await fetchBatch(batchId);
    dueEdit.dueAt = selectedBatch.value.dueAt;
    dueEdit.reason = '';
    await loadPending();
    if (sync && view.value !== 'detail') {
      goView('queue', { batchId });
    }
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function loadPending(): Promise<void> {
  if (!selectedBatch.value) return;
  try {
    pending.value = await fetchPendingSubmissions(
      selectedBatch.value.batchId,
      pendingStatus.value || undefined,
    );
  } catch (err) {
    error.value = messageOf(err);
  }
}

/** 学生新提交后，教师回到本页或切回待审页签时主动刷新，避免列表停留在旧快照。 */
async function refreshBatchArea(): Promise<void> {
  if (!selectedClassId.value) return;
  await loadBatches();
  if (selectedBatch.value) {
    await selectBatch(selectedBatch.value.batchId, false);
  }
}

function handleVisibilityChange(): void {
  if (document.visibilityState === 'visible' && (view.value === 'queue' || view.value === 'detail')) {
    void refreshBatchArea();
  }
}

async function saveDue(): Promise<void> {
  if (!selectedBatch.value) return;
  error.value = '';
  try {
    selectedBatch.value = await patchBatch(selectedBatch.value.batchId, {
      dueAt: dueEdit.dueAt,
      reason: dueEdit.reason || undefined,
      version: selectedBatch.value.version,
    });
    notice.value = '截止时间已修改，只影响本批次';
    await loadBatches();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function refreshDetail(): Promise<void> {
  if (!selectedBatch.value || !submissionDetail.value) return;
  submissionDetail.value = await fetchSubmissionDetail(
    selectedBatch.value.batchId,
    submissionDetail.value.submissionId,
  );
}

async function openSubmission(submissionId: string): Promise<void> {
  if (!selectedBatch.value) return;
  error.value = '';
  notice.value = '';
  try {
    submissionDetail.value = await fetchSubmissionDetail(selectedBatch.value.batchId, submissionId);
    reviewForm.comment = '';
    reviewForm.requiredFix = '';
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function openSubmissionDetail(batchId: string, submissionId: string, sync = true): Promise<void> {
  const batch = await fetchBatch(batchId);
  selectedBatch.value = batch;
  dueEdit.dueAt = batch.dueAt;
  dueEdit.reason = '';
  await loadPending();
  await openSubmission(submissionId);
  if (sync) {
    goView('detail', { batchId, submissionId });
  }
}

async function openVersion(submissionId: string): Promise<void> {
  if (!selectedBatch.value) return;
  error.value = '';
  try {
    submissionDetail.value = await fetchSubmissionDetail(selectedBatch.value.batchId, submissionId);
    reviewForm.comment = '';
    reviewForm.requiredFix = '';
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function submitReview(decision: SubmissionReviewRequest['decision']): Promise<void> {
  if (!selectedBatch.value || !submissionDetail.value) return;
  error.value = '';
  notice.value = '';
  if (!reviewForm.comment.trim()) {
    error.value = '请填写审核意见';
    return;
  }
  if (decision === 'RETURNED' && !reviewForm.requiredFix.trim()) {
    error.value = '退回时必须写明需补齐的材料';
    return;
  }
  reviewing.value = true;
  try {
    const review = await reviewSubmission(selectedBatch.value.batchId, submissionDetail.value.submissionId, {
      decision,
      comment: reviewForm.comment.trim(),
      requiredFix: reviewForm.requiredFix.trim() || undefined,
    });
    notice.value =
      decision === 'PASSED'
        ? `V${review.versionNo} 已通过（第 ${review.roundNo} 轮结论）`
        : `V${review.versionNo} 已退回，学生可据此补交（第 ${review.roundNo} 轮结论）`;
    reviewForm.comment = '';
    reviewForm.requiredFix = '';
    await refreshDetail();
    await loadPending();
    await loadBatches();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    reviewing.value = false;
  }
}

function backToQueue(): void {
  goView('queue', selectedBatch.value ? { batchId: selectedBatch.value.batchId } : {});
}

onMounted(async () => {
  document.addEventListener('visibilitychange', handleVisibilityChange);
  try {
    await loadClasses();
    await loadBatches();
    applyQuery();
  } catch (err) {
    error.value = messageOf(err);
  }
});

onUnmounted(() => {
  document.removeEventListener('visibilitychange', handleVisibilityChange);
});
</script>

<template>
  <div class="page">
    <header class="page__head">
      <div>
        <p class="page__kicker">教学记录 · 批改</p>
        <h1 class="page__title">授课与作业</h1>
        <p class="page__lede">
          实际授课与发布作业分开进行；待审队列逐份审核，结论只作用于当前版本。
        </p>
      </div>
      <label class="field field--inline">
        <span class="field__label">班级</span>
        <select v-model="selectedClassId">
          <option v-for="item in classes" :key="item.classId" :value="item.classId">{{ item.name }}</option>
        </select>
      </label>
    </header>

    <div v-if="error" class="banner banner--error" role="alert">{{ error }}</div>
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>

    <div class="tabs">
      <button type="button" class="tab" :class="{ 'tab--active': view === 'session' }" @click="goView('session')">
        实际授课与进度
      </button>
      <button type="button" class="tab" :class="{ 'tab--active': view === 'batches' }" @click="goView('batches')">
        作业发布
      </button>
      <button type="button" class="tab" :class="{ 'tab--active': view === 'queue' || view === 'detail' }" @click="goView('queue')">
        待审队列
        <span v-if="pendingQueue.length > 0" class="tab__count">{{ pendingQueue.length }}</span>
      </button>
    </div>

    <!-- ========== 实际授课与进度 ========== -->
    <template v-if="view === 'session'">
      <section class="panel">
        <h2 class="panel__title">记录实际授课</h2>
        <form class="paper-form" @submit.prevent="saveSession">
          <div class="field-row">
            <label class="field">
              <span class="field__label">场次编号</span>
              <input v-model="sessionForm.sessionId" placeholder="甲04 场次编号" />
            </label>
            <div class="actions">
              <button type="button" class="btn" @click="loadSession">查询已有记录</button>
            </div>
          </div>
          <div class="field-row">
            <label class="field">
              <span class="field__label">计划开始</span>
              <input v-model="sessionForm.plannedStartAt" type="datetime-local" />
            </label>
            <label class="field">
              <span class="field__label">计划结束</span>
              <input v-model="sessionForm.plannedEndAt" type="datetime-local" />
            </label>
          </div>
          <label class="field">
            <span class="field__label">计划内容</span>
            <input v-model="sessionForm.plannedContent" placeholder="计划授课内容（快照，可空）" />
          </label>
          <div class="field-row">
            <label class="field">
              <span class="field__label">实际开始</span>
              <input v-model="sessionForm.actualStartAt" type="datetime-local" />
            </label>
            <label class="field">
              <span class="field__label">实际结束</span>
              <input v-model="sessionForm.actualEndAt" type="datetime-local" />
            </label>
          </div>
          <label class="field">
            <span class="field__label">实际内容</span>
            <textarea v-model="sessionForm.actualContent" rows="3" placeholder="实际授课内容与进度"></textarea>
          </label>
          <label class="field">
            <span class="field__label">进度说明</span>
            <input v-model="sessionForm.progressNote" placeholder="例外或进度说明，可空" />
          </label>
          <button type="submit" class="btn btn--primary" :disabled="loading">保存实际授课</button>
        </form>
      </section>

      <section v-if="currentRecord" class="panel">
        <h2 class="panel__title">本节确认（记录 {{ currentRecord.recordId }} · {{ currentRecord.status }}）</h2>
        <table v-if="sessionStudents.length > 0" class="data-table">
          <thead>
            <tr>
              <th>学生</th>
              <th>本节完成</th>
              <th>课程已学</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in sessionStudents" :key="row.studentId">
              <td>{{ row.studentName }}</td>
              <td><span class="tag" :class="row.completed ? 'tag--success' : ''">{{ row.completed ? '已完成' : '未确认' }}</span></td>
              <td><span class="tag" :class="row.learned ? 'tag--success' : ''">{{ row.learned ? '已学' : '未确认' }}</span></td>
              <td>
                <button type="button" class="btn btn--small" :disabled="row.completed" @click="markSessionCompleted(row.studentId)">
                  确认本节完成
                </button>
                <button type="button" class="btn btn--small btn--primary" :disabled="row.learned" @click="markLearned(row.studentId)">
                  确认课程已学
                </button>
              </td>
            </tr>
          </tbody>
        </table>
        <p class="state">本节完成与作业通过都不会自动变为课程已学；右侧按钮是唯一入口，且只影响该学生。</p>

        <h3 class="sub-title">更正授课记录</h3>
        <form class="paper-form" @submit.prevent="saveCorrection">
          <div class="field-row">
            <label class="field">
              <span class="field__label">实际内容</span>
              <input v-model="correction.actualContent" placeholder="更正后的实际内容，不改则留空" />
            </label>
            <label class="field">
              <span class="field__label">进度说明</span>
              <input v-model="correction.progressNote" placeholder="更正后的进度说明，不改则留空" />
            </label>
          </div>
          <label class="field">
            <span class="field__label">更正原因</span>
            <input v-model="correction.reason" placeholder="必填，原值、原因与处理人都会留痕" />
          </label>
          <button type="submit" class="btn" :disabled="!correction.reason.trim()">保存更正</button>
        </form>
      </section>
    </template>

    <!-- ========== 作业发布 ========== -->
    <template v-else-if="view === 'batches'">
      <section v-if="publishFeedback" class="panel panel--feedback" data-test="publish-feedback">
        <p class="feedback__title">发布成功：{{ publishFeedback.title }}（批次 {{ publishFeedback.batchNo }}）</p>
        <p class="feedback__meta">已发布给 {{ publishFeedback.receiver }} 名学生，学生端随即出现待提交任务。</p>
        <div class="feedback__actions">
          <button type="button" class="btn btn--primary" @click="goView('queue')">去待审队列</button>
          <button type="button" class="btn btn--ghost" @click="publishFeedback = null">继续发布下一批</button>
        </div>
      </section>

      <section class="panel">
        <h2 class="panel__title">发布作业批次</h2>
        <form class="paper-form" @submit.prevent="createAndPublish">
          <div class="field-row">
            <label class="field">
              <span class="field__label">任务标题</span>
              <input v-model="batchForm.title" required placeholder="如：需求文档与个人分支首次提交" />
            </label>
            <label class="field">
              <span class="field__label">截止时间</span>
              <input v-model="batchForm.dueAt" type="datetime-local" required />
            </label>
          </div>
          <label class="field">
            <span class="field__label">任务说明</span>
            <textarea v-model="batchForm.taskDescription" rows="2" required></textarea>
          </label>
          <div class="field-row">
            <label class="field">
              <span class="field__label">发布范围</span>
              <select v-model="batchForm.scopeType">
                <option value="WHOLE_CLASS">全班</option>
                <option value="SINGLE_STUDENT">单人</option>
                <option value="PART_SELECTION">部分学生</option>
              </select>
            </label>
            <label class="field">
              <span class="field__label">接收名单</span>
              <select v-model="batchForm.receiverIds" multiple>
                <option v-for="student in rosterStudents" :key="student.studentId" :value="student.studentId">
                  {{ student.name }}
                </option>
              </select>
            </label>
          </div>
          <div class="field">
            <span class="field__label">交付清单</span>
            <div v-for="(item, index) in batchItems" :key="index" class="item-row">
              <input v-model="item.itemCode" placeholder="编码" />
              <input v-model="item.itemName" placeholder="名称" />
              <select v-model="item.itemType">
                <option value="TEXT">文本</option>
                <option value="FILE">文件</option>
                <option value="REPO_URL">仓库地址</option>
                <option value="BRANCH_URL">分支地址</option>
                <option value="LINK">链接</option>
              </select>
              <label class="check"><input v-model="item.required" type="checkbox" /> 必交</label>
              <button type="button" class="btn btn--small btn--danger" @click="batchItems.splice(index, 1)">移除</button>
            </div>
            <button type="button" class="btn btn--small" @click="batchItems.push({ itemCode: '', itemName: '', itemType: 'TEXT', required: false })">
              新增交付项
            </button>
          </div>
          <div class="field-row">
            <label class="field">
              <span class="field__label">参考仓库</span>
              <input v-model="batchForm.referenceRepoUrl" placeholder="老师当次准备的仓库（学生不得直接复用）" />
            </label>
            <label class="field">
              <span class="field__label">独立完成要求</span>
              <input v-model="batchForm.independentNote" placeholder="学生须独立完成的部分" />
            </label>
          </div>
          <div class="actions">
            <button type="submit" class="btn btn--primary" :disabled="loading || !batchForm.title.trim() || !batchForm.dueAt">
              {{ loading ? '正在发布…' : '创建草稿并发布' }}
            </button>
            <span class="state">发布后立即通知学生，批次、名单与截止时间独立保存。</span>
          </div>
        </form>
      </section>

      <section class="panel">
        <div class="panel__head">
          <h2 class="panel__title">本班批次</h2>
          <span class="panel__hint">点击批次进入待审队列</span>
        </div>
        <table v-if="batches.length > 0" class="data-table">
          <thead>
            <tr>
              <th>批次号</th>
              <th>标题</th>
              <th>范围</th>
              <th>状态</th>
              <th>截止</th>
              <th>待审</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in batches" :key="row.batchId" class="clickable" @click="selectBatch(row.batchId)">
              <td class="mono">{{ row.batchNo }}</td>
              <td>{{ row.title }}</td>
              <td>{{ row.scopeType }}</td>
              <td>{{ row.status }}</td>
              <td>{{ row.dueAt }}</td>
              <td>{{ row.pendingCount }}</td>
              <td><span class="row-link">进入待审 →</span></td>
            </tr>
          </tbody>
        </table>
        <p v-else class="state">
          本班还没有作业批次。在上方填写任务信息并点「创建草稿并发布」，发布后会出现在这里，学生端同步出现待提交任务。
        </p>
      </section>
    </template>

    <!-- ========== 待审队列 ========== -->
    <template v-else-if="view === 'queue'">
      <section class="panel">
        <div class="panel__head">
          <h2 class="panel__title">待审队列</h2>
          <span v-if="selectedBatch" class="panel__hint">批次 {{ selectedBatch.batchNo }} · 接收 {{ selectedBatch.receiverCount }} 人</span>
        </div>

        <div class="filter-row">
          <label class="field field--inline">
            <span class="field__label">批次</span>
            <select :value="selectedBatch?.batchId ?? ''" @change="selectBatch(($event.target as HTMLSelectElement).value)">
              <option value="" disabled>选择要批改的批次</option>
              <option v-for="row in batches" :key="row.batchId" :value="row.batchId">
                {{ row.batchNo }} · {{ row.title }}（待审 {{ row.pendingCount }}）
              </option>
            </select>
          </label>
          <label class="field field--inline">
            <span class="field__label">状态</span>
            <select v-model="pendingStatus" @change="loadPending">
              <option value="SUBMITTED">待审</option>
              <option value="RETURNED">已退回</option>
              <option value="PASSED">已通过</option>
              <option value="">全部</option>
            </select>
          </label>
          <button type="button" class="btn btn--ghost" data-test="refresh-pending" @click="refreshBatchArea">刷新</button>
        </div>

        <template v-if="selectedBatch">
          <details class="inline-form">
            <summary>修改本批截止时间（只影响本批次）</summary>
            <form class="paper-form" @submit.prevent="saveDue">
              <div class="field-row">
                <label class="field">
                  <span class="field__label">截止时间</span>
                  <input v-model="dueEdit.dueAt" type="datetime-local" />
                </label>
                <label class="field">
                  <span class="field__label">修改原因</span>
                  <input v-model="dueEdit.reason" placeholder="修改原因" />
                </label>
              </div>
              <button type="submit" class="btn btn--small">保存期限</button>
            </form>
          </details>

          <table v-if="pending.length > 0" class="data-table queue-table">
            <thead>
              <tr>
                <th>学生</th>
                <th>版本</th>
                <th>状态</th>
                <th>提交时间</th>
                <th>首次</th>
                <th></th>
              </tr>
            </thead>
            <tbody>
              <tr
                v-for="row in pending"
                :key="row.submissionId"
                class="clickable"
                data-test="open-submission"
                @click="openSubmissionDetail(selectedBatch.batchId, row.submissionId)"
              >
                <td>{{ row.studentName }}</td>
                <td>V{{ row.versionNo }}</td>
                <td>{{ row.status }}</td>
                <td>{{ row.submittedAt }}</td>
                <td>{{ row.firstSubmission ? '是' : '否' }}</td>
                <td><span class="row-link">进入审核 →</span></td>
              </tr>
            </tbody>
          </table>
          <p v-else class="state">
            暂无符合条件的提交。学生提交后会自动出现在这里，点整行即可直接审核，不需要再点「查看」。
          </p>
        </template>

        <p v-else class="state">
          还没有选择批次。先从上方选择一个批次，就会列出该批已提交、待审核的学生版本。
        </p>
      </section>
    </template>

    <!-- ========== 审核详情 ========== -->
    <template v-else>
      <section v-if="submissionDetail" class="panel" data-test="submission-detail">
        <div class="panel__head">
          <div>
            <h2 class="panel__title">
              {{ submissionDetail.studentName }} · V{{ submissionDetail.versionNo }} ·
              {{ submissionDetail.status === 'PASSED' ? '已通过' : submissionDetail.status === 'RETURNED' ? '已退回' : '待审核' }}
            </h2>
            <p class="state">
              提交时间 {{ submissionDetail.submittedAt }} · 快照 {{ submissionDetail.snapshotSaved ? '已留存' : submissionDetail.snapshotNote }}
            </p>
          </div>
          <div class="detail-actions">
            <button type="button" class="btn btn--small" @click="backToQueue">← 返回待审队列</button>
            <button
              type="button"
              class="btn btn--small btn--ghost"
              :disabled="currentQueueIndex <= 0"
              @click="openNeighbor(-1)"
            >
              上一条
            </button>
            <button
              type="button"
              class="btn btn--small btn--ghost"
              :disabled="currentQueueIndex < 0 || currentQueueIndex >= pendingQueue.length - 1"
              @click="openNeighbor(1)"
            >
              下一条
            </button>
          </div>
        </div>

        <p v-if="submissionDetail.summary" class="result-text">说明：{{ submissionDetail.summary }}</p>
        <p class="state">
          仓库：{{ submissionDetail.repoUrl ?? '—' }}　分支：{{ submissionDetail.branchUrl ?? '—' }}
        </p>

        <h3 class="sub-title">提交内容</h3>
        <table class="data-table">
          <thead>
            <tr>
              <th>交付项</th>
              <th>内容</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(item, idx) in submissionDetail.items" :key="item.itemName ?? idx">
              <td>{{ item.itemName }}</td>
              <td>{{ item.textContent ?? item.externalUrl ?? item.fileId ?? '—' }}</td>
            </tr>
          </tbody>
        </table>

        <h3 class="sub-title">版本与审核历史</h3>
        <div v-for="version in submissionDetail.versions" :key="version.submissionId" class="version-row">
          <div class="version-head">
            <button type="button" class="btn btn--small" data-test="open-version" @click="openVersion(version.submissionId)">
              V{{ version.versionNo }}
            </button>
            <span class="tag" :class="version.status === 'PASSED' ? 'tag--success' : ''">{{ version.status }}</span>
            <span class="state">{{ version.submittedAt }}</span>
          </div>
          <p v-if="version.reviews.length === 0" class="state">该版本暂无审核结论</p>
          <div v-for="review in version.reviews" :key="review.reviewId" class="review-row">
            <span class="tag" :class="review.decision === 'PASSED' ? 'tag--success' : 'tag--danger'">
              {{ review.decision === 'PASSED' ? '通过' : '退回' }} · 第 {{ review.roundNo }} 轮
            </span>
            <span class="review-text">{{ review.comment }}</span>
            <span v-if="review.requiredFix" class="state">需补齐：{{ review.requiredFix }}</span>
            <span class="state">{{ review.reviewerName ?? review.reviewerId }} · {{ review.reviewedAt }}</span>
            <span v-if="review.supersededByReviewId" class="tag">已被改判取代</span>
          </div>
        </div>

        <div class="queue-bar">
          <h3 class="sub-title">下结论（仅作用于 V{{ submissionDetail.versionNo }}）</h3>
          <span class="state">
            本轮剩余 {{ remainingCount }} 份<template v-if="currentQueueIndex >= 0"> · 第 {{ currentQueueIndex + 1 }} / {{ pendingQueue.length }} 份</template>
          </span>
        </div>
        <p v-if="submissionDetail.latestReview" class="banner banner--info" role="status">
          该版本已有结论，再次提交会作为改判新增一轮，旧结论保留并标记被取代。
        </p>
        <form class="paper-form" @submit.prevent="submitReview('PASSED')">
          <div class="templates">
            <span class="templates__label">常用评语（本机模板）</span>
            <button
              v-for="template in commentTemplates"
              :key="template"
              type="button"
              class="templates__item"
              @click="insertTemplate(template)"
            >
              {{ template }}
            </button>
          </div>
          <label class="field">
            <span class="field__label">审核意见</span>
            <textarea v-model="reviewForm.comment" rows="2" placeholder="写清问题与需改进点；通过时写评语"></textarea>
          </label>
          <label class="field">
            <span class="field__label">需补齐材料</span>
            <input v-model="reviewForm.requiredFix" data-test="review-required-fix" placeholder="退回时必填" />
          </label>
          <div class="actions">
            <button type="submit" class="btn btn--primary" :disabled="reviewing || !submissionDetail.latestVersion" data-test="review-pass">
              通过
            </button>
            <button
              type="button"
              class="btn btn--danger"
              :disabled="reviewing || !submissionDetail.latestVersion"
              data-test="review-return"
              @click="submitReview('RETURNED')"
            >
              退回并要求补交
            </button>
          </div>
        </form>
        <p v-if="!submissionDetail.latestVersion" class="banner banner--info" role="status">
          该版本已被补交版本取代，只能查看，不能再下结论。
        </p>
      </section>

      <section v-else class="panel">
        <p class="state">正在打开审核详情…</p>
      </section>
    </template>
  </div>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.tab__count {
  display: inline-grid;
  min-width: 18px;
  height: 18px;
  margin-left: 6px;
  padding: 0 5px;
  place-items: center;
  border-radius: 999px;
  background: var(--zx-tint);
  color: var(--zx-brand);
  font-size: 11px;
}

.panel--feedback {
  border-left: 3px solid var(--zx-success);
  background: var(--zx-paper);
}

.feedback__title {
  margin: 0 0 4px;
  color: var(--zx-success);
  font-size: 15px;
  font-weight: 600;
}

.feedback__meta {
  margin: 0 0 10px;
  color: var(--zx-soft);
  font-size: 13px;
}

.feedback__actions {
  display: flex;
  gap: 8px;
}

.filter-row {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 12px;
  margin-bottom: 12px;
}

.inline-form {
  margin-bottom: 12px;
  padding: 10px 12px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-panel);
  background: var(--zx-bg);
}

.inline-form summary {
  color: var(--zx-soft);
  font-size: 12.5px;
  cursor: pointer;
}

.inline-form form {
  margin-top: 10px;
}

.queue-table tbody tr.clickable {
  cursor: pointer;
}

.queue-table tbody tr.clickable:hover {
  background: var(--zx-tint);
}

.row-link {
  color: var(--zx-brand);
  font-size: 12.5px;
  font-weight: 600;
  white-space: nowrap;
}

.detail-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.result-text {
  margin: 4px 0;
  color: var(--zx-ink);
  font-size: 13.5px;
}

.mono {
  font-family: ui-monospace, Menlo, Consolas, monospace;
  font-size: 12.5px;
}

.actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.item-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 6px;
}

.item-row input {
  min-width: 110px;
}

.templates {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 6px;
}

.templates__label {
  color: var(--zx-soft);
  font-size: 12px;
}

.templates__item {
  padding: 3px 8px;
  border: 1px solid var(--zx-line);
  border-radius: 999px;
  background: var(--zx-paper);
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.templates__item:hover {
  border-color: var(--zx-brand);
  color: var(--zx-brand);
}

.version-row {
  padding: 8px 0;
  border-bottom: 1px dashed var(--zx-line);
}

.version-head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.review-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 6px;
  font-size: 12.5px;
}

.review-text {
  color: var(--zx-ink);
}

.queue-bar {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--zx-line);
}

.sub-title {
  margin: 16px 0 8px;
  color: var(--zx-ink);
  font-family: var(--zx-font);
  font-size: 14px;
  font-weight: 600;
}

@media (max-width: 720px) {
  .filter-row {
    flex-direction: column;
    align-items: stretch;
  }

  .detail-actions {
    width: 100%;
    flex-wrap: wrap;
  }
}
</style>
