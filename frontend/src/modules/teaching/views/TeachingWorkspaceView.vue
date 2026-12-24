<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue';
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
  patchBatch,
  publishBatch,
  recordSession,
} from '../api/teaching';
import type { BatchSummary, BatchView, PendingSubmissionView, SessionRecordView, SessionStudentView } from '../types';

const classes = ref<ClassView[]>([]);
const rosterStudents = ref<StudentView[]>([]);
const selectedClassId = ref('');
const activeTab = ref('session');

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
    notice.value = `批次 ${created.batchNo} 已发布，接收 ${published.receiverCount} 人`;
    batchForm.title = '';
    batchForm.taskDescription = '';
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

async function selectBatch(batchId: string): Promise<void> {
  error.value = '';
  try {
    selectedBatch.value = await fetchBatch(batchId);
    dueEdit.dueAt = selectedBatch.value.dueAt;
    dueEdit.reason = '';
    await loadPending();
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

onMounted(async () => {
  try {
    await loadClasses();
    await loadBatches();
  } catch (err) {
    error.value = messageOf(err);
  }
});
</script>

<template>
  <section class="teaching-page">
    <header class="page-head">
      <div>
        <h2>授课与作业</h2>
        <p class="page-sub">实际授课与计划分别保留；全班与单人任务分别成批；课程已学只由负责老师确认。</p>
      </div>
      <el-select v-model="selectedClassId" placeholder="选择班级" style="width: 220px">
        <el-option v-for="item in classes" :key="item.classId" :label="item.name" :value="item.classId" />
      </el-select>
    </header>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="hint" />
    <el-alert v-if="notice" :title="notice" type="success" show-icon :closable="false" class="hint" />

    <el-tabs v-model="activeTab">
      <el-tab-pane label="实际授课与进度" name="session">
        <el-form label-width="120px" class="form-card">
          <el-form-item label="场次编号">
            <el-input v-model="sessionForm.sessionId" style="width: 200px" placeholder="甲04 场次编号" />
            <el-button class="inline-action" @click="loadSession">查询已有记录</el-button>
          </el-form-item>
          <el-form-item label="计划时间">
            <el-date-picker
              v-model="sessionForm.plannedStartAt"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ssZ"
              placeholder="计划开始"
            />
            <el-date-picker
              v-model="sessionForm.plannedEndAt"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ssZ"
              placeholder="计划结束"
              class="inline-action"
            />
          </el-form-item>
          <el-form-item label="计划内容">
            <el-input v-model="sessionForm.plannedContent" placeholder="计划授课内容（快照，可空）" />
          </el-form-item>
          <el-form-item label="实际时间">
            <el-date-picker
              v-model="sessionForm.actualStartAt"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ssZ"
              placeholder="实际开始"
            />
            <el-date-picker
              v-model="sessionForm.actualEndAt"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ssZ"
              placeholder="实际结束"
              class="inline-action"
            />
          </el-form-item>
          <el-form-item label="实际内容">
            <el-input v-model="sessionForm.actualContent" type="textarea" :rows="3" placeholder="实际授课内容与进度" />
          </el-form-item>
          <el-form-item label="进度说明">
            <el-input v-model="sessionForm.progressNote" placeholder="例外或进度说明，可空" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="saveSession">保存实际授课</el-button>
          </el-form-item>
        </el-form>

        <div v-if="currentRecord" class="block">
          <h3>本节确认（记录 {{ currentRecord.recordId }} · {{ currentRecord.status }}）</h3>
          <el-table :data="sessionStudents" size="small">
            <el-table-column prop="studentName" label="学生" width="140" />
            <el-table-column label="本节完成" width="120">
              <template #default="{ row }">
                <el-tag :type="row.completed ? 'success' : 'info'">{{ row.completed ? '已完成' : '未确认' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="课程已学" width="120">
              <template #default="{ row }">
                <el-tag :type="row.learned ? 'success' : 'info'">{{ row.learned ? '已学' : '未确认' }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作">
              <template #default="{ row }">
                <el-button size="small" :disabled="row.completed" @click="markSessionCompleted(row.studentId)">
                  确认本节完成
                </el-button>
                <el-button size="small" type="primary" :disabled="row.learned" @click="markLearned(row.studentId)">
                  确认课程已学
                </el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-alert
            class="hint"
            type="info"
            :closable="false"
            title="本节完成与作业通过都不会自动变为课程已学；右侧按钮是唯一入口，且只影响该学生。"
          />

          <h3>更正授课记录</h3>
          <el-form label-width="120px">
            <el-form-item label="实际内容">
              <el-input v-model="correction.actualContent" placeholder="更正后的实际内容，不改则留空" />
            </el-form-item>
            <el-form-item label="进度说明">
              <el-input v-model="correction.progressNote" placeholder="更正后的进度说明，不改则留空" />
            </el-form-item>
            <el-form-item label="更正原因">
              <el-input v-model="correction.reason" placeholder="必填，原值、原因与处理人都会留痕" />
            </el-form-item>
            <el-form-item>
              <el-button :disabled="!correction.reason.trim()" @click="saveCorrection">保存更正</el-button>
            </el-form-item>
          </el-form>
        </div>
      </el-tab-pane>

      <el-tab-pane label="作业发布与待审" name="batch">
        <el-form label-width="120px" class="form-card">
          <el-form-item label="任务标题">
            <el-input v-model="batchForm.title" placeholder="如：需求文档与个人分支首次提交" />
          </el-form-item>
          <el-form-item label="任务说明">
            <el-input v-model="batchForm.taskDescription" type="textarea" :rows="2" />
          </el-form-item>
          <el-form-item label="截止时间">
            <el-date-picker
              v-model="batchForm.dueAt"
              type="datetime"
              value-format="YYYY-MM-DDTHH:mm:ssZ"
              placeholder="本批截止时间"
            />
          </el-form-item>
          <el-form-item label="发布范围">
            <el-radio-group v-model="batchForm.scopeType">
              <el-radio value="WHOLE_CLASS">全班</el-radio>
              <el-radio value="SINGLE_STUDENT">单人</el-radio>
              <el-radio value="PART_SELECTION">部分学生</el-radio>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="接收名单">
            <el-select v-model="batchForm.receiverIds" multiple placeholder="选择接收学生" style="width: 100%">
              <el-option
                v-for="student in rosterStudents"
                :key="student.studentId"
                :label="student.name"
                :value="student.studentId"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="交付清单">
            <div class="item-editor">
              <div v-for="(item, index) in batchItems" :key="index" class="item-row">
                <el-input v-model="item.itemCode" placeholder="编码" style="width: 120px" />
                <el-input v-model="item.itemName" placeholder="名称" style="width: 160px" />
                <el-select v-model="item.itemType" style="width: 140px">
                  <el-option label="文本" value="TEXT" />
                  <el-option label="文件" value="FILE" />
                  <el-option label="仓库地址" value="REPO_URL" />
                  <el-option label="分支地址" value="BRANCH_URL" />
                  <el-option label="链接" value="LINK" />
                </el-select>
                <el-checkbox v-model="item.required">必交</el-checkbox>
                <el-button link type="danger" @click="batchItems.splice(index, 1)">移除</el-button>
              </div>
              <el-button link type="primary" @click="batchItems.push({ itemCode: '', itemName: '', itemType: 'TEXT', required: false })">
                新增交付项
              </el-button>
            </div>
          </el-form-item>
          <el-form-item label="参考仓库">
            <el-input v-model="batchForm.referenceRepoUrl" placeholder="老师当次准备的仓库（学生不得直接复用）" />
          </el-form-item>
          <el-form-item label="独立完成要求">
            <el-input v-model="batchForm.independentNote" placeholder="学生须独立完成的部分" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="loading" @click="createAndPublish">创建草稿并发布</el-button>
          </el-form-item>
        </el-form>

        <h3>本班批次</h3>
        <el-table :data="batches" size="small" @row-click="(row: BatchSummary) => selectBatch(row.batchId)">
          <el-table-column prop="batchNo" label="批次号" width="170" />
          <el-table-column prop="title" label="标题" />
          <el-table-column prop="scopeType" label="范围" width="130" />
          <el-table-column prop="status" label="状态" width="110" />
          <el-table-column prop="dueAt" label="截止" width="220" />
          <el-table-column prop="pendingCount" label="待审" width="80" />
        </el-table>

        <div v-if="selectedBatch" class="block">
          <h3>批次 {{ selectedBatch.batchNo }} · 接收 {{ selectedBatch.receiverCount }} 人</h3>
          <el-form label-width="120px">
            <el-form-item label="修改截止时间">
              <el-date-picker
                v-model="dueEdit.dueAt"
                type="datetime"
                value-format="YYYY-MM-DDTHH:mm:ssZ"
                placeholder="新的截止时间"
              />
              <el-input v-model="dueEdit.reason" placeholder="修改原因" class="inline-action" />
              <el-button class="inline-action" @click="saveDue">保存期限</el-button>
            </el-form-item>
          </el-form>

          <div class="pending-head">
            <h4>提交记录</h4>
            <el-select v-model="pendingStatus" style="width: 160px" @change="loadPending">
              <el-option label="待审" value="SUBMITTED" />
              <el-option label="已退回" value="RETURNED" />
              <el-option label="已通过" value="PASSED" />
              <el-option label="全部" value="" />
            </el-select>
          </div>
          <el-table :data="pending" size="small">
            <el-table-column prop="studentName" label="学生" width="140" />
            <el-table-column prop="versionNo" label="版本" width="80" />
            <el-table-column prop="status" label="状态" width="120" />
            <el-table-column prop="submittedAt" label="提交时间" width="240" />
            <el-table-column label="首次" width="80">
              <template #default="{ row }">{{ row.firstSubmission ? '是' : '否' }}</template>
            </el-table-column>
          </el-table>
          <p v-if="pending.length === 0" class="empty">暂无符合条件的提交</p>
        </div>
      </el-tab-pane>
    </el-tabs>
  </section>
</template>

<style scoped>
.teaching-page {
  max-width: 1100px;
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
  margin-top: 12px;
}

.inline-action {
  margin-left: 8px;
}

.block {
  margin-top: 24px;
}

.item-editor {
  width: 100%;
}

.item-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.pending-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 16px;
}

.empty {
  color: var(--zx-soft);
  font-size: 13px;
}
</style>
