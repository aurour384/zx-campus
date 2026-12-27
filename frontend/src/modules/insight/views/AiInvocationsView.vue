<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import {
  confirmAiInvocation,
  createAiInvocation,
  fetchAiInvocationDetail,
  fetchAiInvocations,
  recordLateResult,
  retryAiInvocation,
} from '../api/aiInvocations';
import type {
  AiAttempt,
  AiInvocation,
  AiInvocationDetail,
  AiInvocationStatus,
  CreateAiInvocationPayload,
} from '../types';
import { formatDateTime } from '../utils/format';

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger';

const STATUS_LABELS: Record<AiInvocationStatus, string> = {
  PENDING: '待处理',
  PROCESSING: '处理中',
  SUCCEEDED: '已完成',
  FAILED: '失败',
  MANUAL_HANDLED: '人工已处理',
};

const STATUS_TAG_TYPES: Record<AiInvocationStatus, TagType> = {
  PENDING: 'info',
  PROCESSING: 'primary',
  SUCCEEDED: 'success',
  FAILED: 'danger',
  MANUAL_HANDLED: 'warning',
};

const statusOptions = (Object.keys(STATUS_LABELS) as AiInvocationStatus[]).map((value) => ({
  value,
  label: STATUS_LABELS[value],
}));

const list = ref<AiInvocation[]>([]);
const listLoading = ref(false);
const listError = ref('');
const filters = reactive<{ bizType: string; bizId: string; status: AiInvocationStatus | '' }>({
  bizType: '',
  bizId: '',
  status: '',
});

const createOpen = ref(false);
const createSubmitting = ref(false);
const createError = ref('');
const createForm = reactive({
  bizType: 'LESSON_PLAN',
  bizId: 'plan-demo-01',
  capabilityCode: 'LESSON_PLAN_REVIEW',
  capabilityVersion: 'v1.0',
  inputVersion: 'plan-v3',
  initiatorId: 'teacher-01',
  resultTarget: 'lessonPlan.reviewResult',
});
const createHint = '能力版本号包含 fail 时：同一业务对象首次调用失败、重试成功（模拟规则）';

const detailOpen = ref(false);
const detail = ref<AiInvocationDetail | null>(null);
const detailLoading = ref(false);
const detailError = ref('');
const actionBusy = ref(false);

const confirmOperator = ref('operator-01');
const confirmOutput = ref('');
const lateOutput = ref('');
const lateSimulated = ref(true);

// 异步任务化（PR #43）后发起/重试先返回待处理状态，详情页按固定间隔轮询到终态
const POLL_INTERVAL_MS = 1000;
const MAX_POLL_ATTEMPTS = 130;
let pollTimer: ReturnType<typeof setTimeout> | null = null;
let pollAttempts = 0;

function isTerminalStatus(status: AiInvocationStatus): boolean {
  return status === 'SUCCEEDED' || status === 'FAILED' || status === 'MANUAL_HANDLED';
}

function stopPolling(): void {
  if (pollTimer !== null) {
    clearTimeout(pollTimer);
    pollTimer = null;
  }
  pollAttempts = 0;
}

function schedulePoll(id: string): void {
  if (pollTimer !== null) {
    clearTimeout(pollTimer);
    pollTimer = null;
  }
  if (pollAttempts >= MAX_POLL_ATTEMPTS) {
    return;
  }
  pollAttempts += 1;
  pollTimer = setTimeout(async () => {
    pollTimer = null;
    if (!detailOpen.value || !detail.value || detail.value.invocation.id !== id) {
      pollAttempts = 0;
      return;
    }
    try {
      const latest = await fetchAiInvocationDetail(id);
      detail.value = latest;
      detailError.value = '';
      if (!isTerminalStatus(latest.invocation.status)) {
        schedulePoll(id);
        return;
      }
      pollAttempts = 0;
      await loadList();
    } catch {
      // 轮询失败不打断页面，用户可手动点「刷新」重试
      pollAttempts = 0;
    }
  }, POLL_INTERVAL_MS);
}

function ensurePolling(detailValue: AiInvocationDetail): void {
  if (isTerminalStatus(detailValue.invocation.status)) {
    stopPolling();
    return;
  }
  if (pollTimer === null) {
    pollAttempts = 0;
  }
  schedulePoll(detailValue.invocation.id);
}

function messageOf(error: unknown): string {
  return error instanceof Error && error.message ? error.message : '请求失败，请稍后重试';
}

function statusLabel(status: AiInvocationStatus): string {
  return STATUS_LABELS[status];
}

function statusTagType(status: AiInvocationStatus): TagType {
  return STATUS_TAG_TYPES[status];
}

function attemptStatusLabel(status: AiAttempt['status']): string {
  return status === 'SUCCEEDED' ? '成功' : '失败';
}

async function loadList(): Promise<void> {
  listLoading.value = true;
  listError.value = '';
  try {
    list.value = await fetchAiInvocations({
      bizType: filters.bizType.trim(),
      bizId: filters.bizId.trim(),
      status: filters.status || undefined,
    });
  } catch (error) {
    listError.value = messageOf(error);
  } finally {
    listLoading.value = false;
  }
}

function resetFilters(): void {
  filters.bizType = '';
  filters.bizId = '';
  filters.status = '';
  void loadList();
}

async function loadDetail(id: string): Promise<void> {
  detailLoading.value = true;
  detailError.value = '';
  try {
    detail.value = await fetchAiInvocationDetail(id);
    ensurePolling(detail.value);
  } catch (error) {
    detailError.value = messageOf(error);
  } finally {
    detailLoading.value = false;
  }
}

async function openDetail(row: AiInvocation): Promise<void> {
  detailOpen.value = true;
  detail.value = null;
  confirmOutput.value = '';
  lateOutput.value = '';
  lateSimulated.value = true;
  await loadDetail(row.id);
}

function openCreate(): void {
  createError.value = '';
  createOpen.value = true;
}

async function submitCreate(): Promise<void> {
  if (!createForm.bizType.trim() || !createForm.bizId.trim()
    || !createForm.capabilityCode.trim() || !createForm.capabilityVersion.trim()
    || !createForm.initiatorId.trim()) {
    createError.value = '业务类型、业务编号、能力编码、能力版本、发起人不能为空';
    return;
  }
  createSubmitting.value = true;
  createError.value = '';
  const payload: CreateAiInvocationPayload = {
    bizType: createForm.bizType.trim(),
    bizId: createForm.bizId.trim(),
    capabilityCode: createForm.capabilityCode.trim(),
    capabilityVersion: createForm.capabilityVersion.trim(),
    inputVersion: createForm.inputVersion.trim() || undefined,
    initiatorId: createForm.initiatorId.trim(),
    resultTarget: createForm.resultTarget.trim() || undefined,
  };
  try {
    const created = await createAiInvocation(payload);
    createOpen.value = false;
    ElMessage.success('已发起调用');
    await loadList();
    detailOpen.value = true;
    detail.value = created;
    detailError.value = '';
    ensurePolling(created);
  } catch (error) {
    createError.value = messageOf(error);
  } finally {
    createSubmitting.value = false;
  }
}

async function doRetry(): Promise<void> {
  if (!detail.value) {
    return;
  }
  actionBusy.value = true;
  try {
    detail.value = await retryAiInvocation(detail.value.invocation.id);
    ensurePolling(detail.value);
    ElMessage.success('已重试，保留各次结果与原因');
    await loadList();
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    actionBusy.value = false;
  }
}

async function doConfirm(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!confirmOperator.value.trim()) {
    ElMessage.error('请填写确认人');
    return;
  }
  actionBusy.value = true;
  try {
    detail.value = await confirmAiInvocation(detail.value.invocation.id, {
      operator: confirmOperator.value.trim(),
      output: confirmOutput.value.trim() || undefined,
    });
    confirmOutput.value = '';
    ElMessage.success('已人工确认；此后的迟到结果将单独留存');
    await loadList();
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    actionBusy.value = false;
  }
}

async function dolateResult(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!lateOutput.value.trim()) {
    ElMessage.error('请填写迟到的结果内容');
    return;
  }
  actionBusy.value = true;
  try {
    detail.value = await recordLateResult(detail.value.invocation.id, {
      output: lateOutput.value.trim(),
      simulated: lateSimulated.value,
    });
    lateOutput.value = '';
    ElMessage.success('迟到结果已单独留存，不覆盖确认版');
  } catch (error) {
    ElMessage.error(messageOf(error));
  } finally {
    actionBusy.value = false;
  }
}

onMounted(() => {
  void loadList();
});

onBeforeUnmount(() => {
  stopPolling();
});
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">AI 调用记录</h1>
    <p class="page__lede">每次调用保存输入输出快照与关联学生，按时间可回看。</p>
  </header>


  <section class="page">
    <div class="page-head">
      <div class="title-row">
        <h1 class="page-title">AI 调用记录</h1>
        <el-tag type="warning" effect="plain" size="small">当前能力为模拟服务</el-tag>
      </div>
      <div class="head-actions">
        <el-button type="primary" @click="openCreate">发起调用</el-button>
      </div>
    </div>

    <div class="filter-bar">
      <el-input
        v-model="filters.bizType"
        class="filter-input"
        placeholder="业务类型，如 LESSON_PLAN"
        clearable
        @keyup.enter="loadList"
      />
      <el-input
        v-model="filters.bizId"
        class="filter-input"
        placeholder="业务编号，如 plan-01"
        clearable
        @keyup.enter="loadList"
      />
      <el-select v-model="filters.status" class="filter-select" placeholder="处理状态" clearable>
        <el-option label="全部状态" value="" />
        <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-button type="primary" :loading="listLoading" @click="loadList">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <div v-if="listError" class="state-block state-error">
      <span>调用记录加载失败：{{ listError }}</span>
      <el-button size="small" @click="loadList">重试</el-button>
    </div>
    <div v-else-if="listLoading && list.length === 0" class="state-block">正在加载调用记录…</div>
    <el-table v-else v-loading="listLoading" :data="list" class="record-table" empty-text="暂无调用记录，可点击「发起调用」体验">
      <el-table-column prop="id" label="编号" width="70" />
      <el-table-column label="业务对象" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.bizType }}</div>
          <div class="cell-sub">{{ row.bizId }}</div>
        </template>
      </el-table-column>
      <el-table-column label="能力与版本" min-width="190">
        <template #default="{ row }">
          <div class="cell-main">{{ row.capabilityCode }}</div>
          <div class="cell-sub">@{{ row.capabilityVersion }}</div>
        </template>
      </el-table-column>
      <el-table-column label="资料版本" width="110">
        <template #default="{ row }">{{ row.inputVersion ?? '—' }}</template>
      </el-table-column>
      <el-table-column prop="initiatorId" label="发起人" width="110" />
      <el-table-column label="处理状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" effect="light">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="结果来源" width="100">
        <template #default="{ row }">
          <el-tag v-if="row.simulated" type="warning" effect="plain" size="small">模拟</el-tag>
          <span v-else>真实</span>
        </template>
      </el-table-column>
      <el-table-column label="输出去向" min-width="150">
        <template #default="{ row }">{{ row.resultTarget ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="140">
        <template #default="{ row }">{{ formatDateTime(row.createdAt, true) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer v-model="detailOpen" size="720px" :title="detail ? `调用记录 #${detail.invocation.id}` : '调用记录详情'">
      <div v-if="detailLoading && !detail" class="state-block">正在加载详情…</div>
      <div v-else-if="detailError" class="state-block state-error">
        <span>详情加载失败：{{ detailError }}</span>
        <el-button size="small" @click="detail && loadDetail(detail.invocation.id)">重试</el-button>
      </div>
      <template v-else-if="detail">
        <el-descriptions :column="2" border class="detail-desc">
          <el-descriptions-item label="业务对象">{{ detail.invocation.bizType }} / {{ detail.invocation.bizId }}</el-descriptions-item>
          <el-descriptions-item label="处理状态">
            <el-tag :type="statusTagType(detail.invocation.status)" effect="light">
              {{ statusLabel(detail.invocation.status) }}
            </el-tag>
            <span
              v-if="!isTerminalStatus(detail.invocation.status)"
              class="action-hint"
            >异步处理中，正在自动刷新…</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.taskId" label="异步任务编号">{{ detail.taskId }}</el-descriptions-item>
          <el-descriptions-item label="能力编码">{{ detail.invocation.capabilityCode }}</el-descriptions-item>
          <el-descriptions-item label="能力版本">{{ detail.invocation.capabilityVersion }}</el-descriptions-item>
          <el-descriptions-item label="资料版本">{{ detail.invocation.inputVersion ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="发起人">{{ detail.invocation.initiatorId }}</el-descriptions-item>
          <el-descriptions-item label="输出去向">{{ detail.invocation.resultTarget ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="结果来源">
            <el-tag v-if="detail.invocation.simulated" type="warning" effect="plain" size="small">模拟</el-tag>
            <span v-else>真实</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.invocation.errorCode" label="失败原因" :span="2">
            {{ detail.invocation.errorCode }}：{{ detail.invocation.errorMessage }}
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.invocation.confirmedBy" label="人工确认人">
            {{ detail.invocation.confirmedBy }}
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.invocation.confirmedBy" label="确认时间">
            {{ formatDateTime(detail.invocation.confirmedAt, true) }}
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.invocation.confirmedBy" label="确认采用的输出" :span="2">
            <pre class="output-pre">{{ detail.invocation.adoptedOutput ?? '（人工直接处理，无采用输出）' }}</pre>
          </el-descriptions-item>
        </el-descriptions>

        <div class="attempts-head">
          <h2 class="section-title">各次尝试</h2>
          <span class="section-hint">重试保留各次结果与原因；人工确认后迟到的结果单独标记</span>
        </div>
        <el-table :data="detail.attempts" size="small" class="attempt-table">
          <el-table-column prop="attemptNo" label="第几次" width="70" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.status === 'SUCCEEDED' ? 'success' : 'danger'" effect="light" size="small">
                {{ attemptStatusLabel(row.status) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="来源" width="80">
            <template #default="{ row }">
              <el-tag v-if="row.simulated" type="warning" effect="plain" size="small">模拟</el-tag>
              <span v-else>真实</span>
            </template>
          </el-table-column>
          <el-table-column label="迟到" width="70">
            <template #default="{ row }">
              <el-tag v-if="row.lateResult" type="warning" effect="dark" size="small">迟到</el-tag>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column label="结果 / 原因" min-width="220">
            <template #default="{ row }">
              <template v-if="row.output">
                <pre class="output-pre">{{ row.output }}</pre>
              </template>
              <span v-else class="cell-sub">{{ row.errorCode }}：{{ row.errorMessage }}</span>
            </template>
          </el-table-column>
          <el-table-column label="开始时间" width="140">
            <template #default="{ row }">{{ formatDateTime(row.startedAt, true) }}</template>
          </el-table-column>
        </el-table>

        <div class="action-panel">
          <div v-if="detail.invocation.status === 'FAILED'" class="action-row">
            <el-button type="primary" :loading="actionBusy" @click="doRetry">重试</el-button>
            <span class="action-hint">失败后可重试，各次尝试都会保留</span>
          </div>

          <div v-if="detail.invocation.status !== 'MANUAL_HANDLED'" class="action-block">
            <h3 class="action-title">人工确认</h3>
            <div class="action-row">
              <el-input v-model="confirmOperator" class="operator-input" placeholder="确认人账号" />
              <el-input
                v-model="confirmOutput"
                class="output-input"
                placeholder="采用结论（留空则采用最近一次成功结果）"
              />
              <el-button type="primary" :loading="actionBusy" @click="doConfirm">确认</el-button>
            </div>
            <div class="action-hint">确认后状态变为「人工已处理」，之后迟到的结果单独留存，不覆盖确认版</div>
          </div>

          <div v-if="detail.invocation.status === 'MANUAL_HANDLED'" class="action-block">
            <h3 class="action-title">登记迟到结果</h3>
            <div class="action-row">
              <el-input v-model="lateOutput" class="output-input" placeholder="迟到的结果内容" />
              <el-checkbox v-model="lateSimulated">模拟</el-checkbox>
              <el-button type="primary" :loading="actionBusy" @click="dolateResult">登记</el-button>
            </div>
            <div class="action-hint">迟到结果只追加到尝试明细，不覆盖已确认的输出</div>
          </div>
        </div>
      </template>
    </el-drawer>

    <el-dialog v-model="createOpen" title="发起 AI 调用" width="560px">
      <div class="create-form">
        <label class="form-item">
          <span class="form-label">业务类型</span>
          <el-input v-model="createForm.bizType" placeholder="如 LESSON_PLAN" />
        </label>
        <label class="form-item">
          <span class="form-label">业务编号</span>
          <el-input v-model="createForm.bizId" placeholder="如 plan-01" />
        </label>
        <label class="form-item">
          <span class="form-label">能力编码</span>
          <el-input v-model="createForm.capabilityCode" placeholder="如 LESSON_PLAN_REVIEW" />
        </label>
        <label class="form-item">
          <span class="form-label">能力版本</span>
          <el-input v-model="createForm.capabilityVersion" placeholder="如 v1.0" />
        </label>
        <div class="form-hint">{{ createHint }}</div>
        <label class="form-item">
          <span class="form-label">资料版本</span>
          <el-input v-model="createForm.inputVersion" placeholder="如 plan-v3" />
        </label>
        <label class="form-item">
          <span class="form-label">发起人</span>
          <el-input v-model="createForm.initiatorId" placeholder="如 teacher-01" />
        </label>
        <label class="form-item">
          <span class="form-label">输出去向</span>
          <el-input v-model="createForm.resultTarget" placeholder="如 lessonPlan.reviewResult" />
        </label>
        <div v-if="createError" class="state-error form-error">{{ createError }}</div>
      </div>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreate">发起调用</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: var(--zx-ink);
}

.filter-bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.filter-input {
  width: 220px;
}

.filter-select {
  width: 150px;
}

.state-block {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
  border-radius: 8px;
  background: var(--zx-paper);
  border: 1px solid var(--zx-line);
  color: var(--zx-soft);
}

.state-error {
  color: #b42318;
  border-color: #f3c4c0;
  background: #fff7f6;
}

.record-table {
  border-radius: 8px;
  overflow: hidden;
}

.cell-main {
  color: var(--zx-ink);
  font-weight: 500;
}

.cell-sub {
  color: var(--zx-soft);
  font-size: 12px;
}

.detail-desc {
  margin-bottom: 16px;
}

.attempts-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin: 4px 0 8px;
}

.section-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}

.section-hint {
  font-size: 12px;
  color: var(--zx-soft);
}

.output-pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 12px;
  line-height: 18px;
}

.action-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--zx-line);
}

.action-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.action-title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.action-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.operator-input {
  width: 140px;
}

.output-input {
  flex: 1;
}

.action-hint {
  font-size: 12px;
  color: var(--zx-soft);
}

.create-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.form-item {
  display: flex;
  align-items: center;
  gap: 10px;
}

.form-label {
  flex: 0 0 76px;
  font-size: 13px;
  color: var(--zx-soft);
}

.form-hint {
  margin-left: 86px;
  font-size: 12px;
  color: var(--zx-soft);
}

.form-error {
  padding: 8px 12px;
  border-radius: 6px;
  font-size: 12px;
}
</style>
