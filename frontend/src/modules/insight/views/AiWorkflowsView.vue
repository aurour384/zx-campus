<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import {
  createAiWorkflow,
  disableAiWorkflow,
  fetchAiWorkflowDetail,
  fetchAiWorkflows,
  invokeAiWorkflow,
  publishAiWorkflow,
  saveAiWorkflowSteps,
  verifyAiWorkflow,
} from '../api/aiWorkflows';
import type {
  AiWorkflow,
  AiWorkflowRunResult,
  AiWorkflowStatus,
  AiWorkflowStep,
  AiWorkflowVerifyResult,
} from '../types';
import { formatDateTime } from '../utils/format';

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger';

const STATUS_LABELS: Record<AiWorkflowStatus, string> = {
  DRAFT: '草稿',
  VERIFIED: '联调通过',
  VERIFY_FAILED: '联调失败',
  PUBLISHED: '已发布',
  DISABLED: '已停用',
};

const STATUS_TAG_TYPES: Record<AiWorkflowStatus, TagType> = {
  DRAFT: 'info',
  VERIFIED: 'success',
  VERIFY_FAILED: 'danger',
  PUBLISHED: 'primary',
  DISABLED: 'warning',
};

const workflows = ref<AiWorkflow[]>([]);
const loading = ref(false);
const error = ref('');

const createOpen = ref(false);
const createSubmitting = ref(false);
const createError = ref('');
const createForm = reactive({
  workflowCode: '',
  name: '',
  purpose: '',
  scene: '',
});

const detailOpen = ref(false);
const detail = ref<AiWorkflow | null>(null);
const detailLoading = ref(false);
const detailError = ref('');
const stepDrafts = ref<AiWorkflowStep[]>([]);
const tester = ref('tester-01');
const publisher = ref('publisher-01');
const bizId = ref('demo-biz-01');
const busy = ref(false);
const verifyResult = ref<AiWorkflowVerifyResult | null>(null);
const runResult = ref<AiWorkflowRunResult | null>(null);

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: AiWorkflowStatus): string {
  return STATUS_LABELS[status];
}

function statusTagType(status: AiWorkflowStatus): TagType {
  return STATUS_TAG_TYPES[status];
}

function editable(status: AiWorkflowStatus | undefined): boolean {
  return status === 'DRAFT' || status === 'VERIFY_FAILED' || status === 'VERIFIED';
}

async function loadWorkflows(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    workflows.value = await fetchAiWorkflows();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function loadDetail(id: number): Promise<void> {
  detailLoading.value = true;
  detailError.value = '';
  try {
    const data = await fetchAiWorkflowDetail(id);
    detail.value = data;
    stepDrafts.value = data.steps.map((step) => ({ ...step }));
  } catch (err) {
    detailError.value = messageOf(err);
  } finally {
    detailLoading.value = false;
  }
}

async function openDetail(row: AiWorkflow): Promise<void> {
  detailOpen.value = true;
  detail.value = null;
  verifyResult.value = null;
  runResult.value = null;
  await loadDetail(row.id);
}

function openCreate(): void {
  createError.value = '';
  createOpen.value = true;
}

async function submitCreate(): Promise<void> {
  if (!createForm.workflowCode.trim() || !createForm.name.trim() || !createForm.purpose.trim()) {
    createError.value = '编排编码、名称、用途不能为空';
    return;
  }
  createSubmitting.value = true;
  createError.value = '';
  try {
    const created = await createAiWorkflow({
      workflowCode: createForm.workflowCode.trim(),
      name: createForm.name.trim(),
      purpose: createForm.purpose.trim(),
      scene: createForm.scene.trim() || undefined,
    });
    ElMessage.success('已新建编排草稿');
    createOpen.value = false;
    await loadWorkflows();
    detailOpen.value = true;
    detail.value = created;
    stepDrafts.value = [];
    verifyResult.value = null;
    runResult.value = null;
  } catch (err) {
    createError.value = messageOf(err);
  } finally {
    createSubmitting.value = false;
  }
}

function addStep(): void {
  stepDrafts.value.push({
    stepOrder: stepDrafts.value.length + 1,
    skillCode: '',
    skillVersion: '',
    inputSource: '',
    outputTarget: '',
  });
}

function removeStep(index: number): void {
  stepDrafts.value.splice(index, 1);
  stepDrafts.value.forEach((step, idx) => {
    step.stepOrder = idx + 1;
  });
}

async function doSaveSteps(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (stepDrafts.value.length === 0) {
    ElMessage.error('至少需要一个编排步骤');
    return;
  }
  for (const step of stepDrafts.value) {
    if (!step.skillCode.trim() || !step.skillVersion.trim()
      || !step.inputSource.trim() || !step.outputTarget.trim()) {
      ElMessage.error('步骤的技能编码、版本、读取资料、输出去向不能为空');
      return;
    }
  }
  busy.value = true;
  try {
    detail.value = await saveAiWorkflowSteps(detail.value.id, stepDrafts.value.map((step) => ({
      stepOrder: step.stepOrder,
      skillCode: step.skillCode.trim(),
      skillVersion: step.skillVersion.trim(),
      inputSource: step.inputSource.trim(),
      outputTarget: step.outputTarget.trim(),
    })));
    stepDrafts.value = detail.value.steps.map((step) => ({ ...step }));
    verifyResult.value = null;
    ElMessage.success('步骤已保存，需重新联调');
    await loadWorkflows();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

async function doVerify(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!tester.value.trim()) {
    ElMessage.error('请填写联调测试人');
    return;
  }
  busy.value = true;
  try {
    const result = await verifyAiWorkflow(detail.value.id, tester.value.trim());
    verifyResult.value = result;
    detail.value = result.workflow;
    if (result.workflow.status === 'VERIFIED') {
      ElMessage.success('联调通过');
    } else {
      ElMessage.warning(`联调失败：${result.workflow.verifyMessage ?? '未知原因'}`);
    }
    await loadWorkflows();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

async function doPublish(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!publisher.value.trim()) {
    ElMessage.error('请填写发布人');
    return;
  }
  busy.value = true;
  try {
    detail.value = await publishAiWorkflow(detail.value.id, publisher.value.trim());
    ElMessage.success('已发布；联调所用技能版本已开放');
    await loadWorkflows();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

async function doDisable(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!publisher.value.trim()) {
    ElMessage.error('请填写停用人');
    return;
  }
  busy.value = true;
  try {
    detail.value = await disableAiWorkflow(detail.value.id, publisher.value.trim());
    ElMessage.success('已停用，不再接收新调用');
    await loadWorkflows();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

async function doInvoke(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!bizId.value.trim()) {
    ElMessage.error('请填写业务编号');
    return;
  }
  busy.value = true;
  try {
    runResult.value = await invokeAiWorkflow(detail.value.id, bizId.value.trim());
    if (runResult.value.success) {
      ElMessage.success('调用完成（模拟能力）');
    } else {
      ElMessage.warning('调用存在失败步骤');
    }
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

onMounted(() => {
  void loadWorkflows();
});
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">AI 工作流</h1>
    <p class="page__lede">编排步骤与版本；步骤可含真实或模拟执行。</p>
  </header>


  <section class="page">
    <div class="page-head">
      <div class="title-row">
        <h1 class="page-title">AI 能力编排</h1>
        <el-tag type="warning" effect="plain" size="small">能力执行为模拟服务</el-tag>
      </div>
      <el-button type="primary" @click="openCreate">新建编排</el-button>
    </div>

    <div v-if="error" class="state-block state-error">
      <span>编排列表加载失败：{{ error }}</span>
      <el-button size="small" @click="loadWorkflows">重试</el-button>
    </div>
    <div v-else-if="loading && workflows.length === 0" class="state-block">正在加载编排…</div>
    <el-table
      v-else
      v-loading="loading"
      :data="workflows"
      class="workflow-table"
      empty-text="暂无编排，可点击「新建编排」"
    >
      <el-table-column label="编排" min-width="180">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div class="cell-sub">{{ row.workflowCode }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="purpose" label="用途" min-width="200" show-overflow-tooltip />
      <el-table-column label="业务流程" width="110">
        <template #default="{ row }">{{ row.scene ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" effect="light">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="步骤数" width="80">
        <template #default="{ row }">{{ row.steps.length }}</template>
      </el-table-column>
      <el-table-column label="联调测试人" width="110">
        <template #default="{ row }">{{ row.verifiedBy ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="发布人" width="100">
        <template #default="{ row }">{{ row.publishedBy ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="更新时间" width="140">
        <template #default="{ row }">{{ formatDateTime(row.updatedAt, true) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer v-model="detailOpen" size="820px" :title="detail ? `${detail.name} · 编排与发布` : '编排详情'">
      <div v-if="detailLoading && !detail" class="state-block">正在加载编排详情…</div>
      <div v-else-if="detailError" class="state-block state-error">
        <span>编排详情加载失败：{{ detailError }}</span>
        <el-button size="small" @click="detail && loadDetail(detail.id)">重试</el-button>
      </div>
      <template v-else-if="detail">
        <el-descriptions :column="2" border class="detail-desc">
          <el-descriptions-item label="编排编码">{{ detail.workflowCode }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            <el-tag :type="statusTagType(detail.status)" effect="light">{{ statusLabel(detail.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="用途" :span="2">{{ detail.purpose }}</el-descriptions-item>
          <el-descriptions-item label="业务流程">{{ detail.scene ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="联调">
            <span v-if="detail.verifiedBy">{{ detail.verifiedBy }} · {{ formatDateTime(detail.verifiedAt, true) }}</span>
            <span v-else>未联调</span>
          </el-descriptions-item>
          <el-descriptions-item label="发布">
            <span v-if="detail.publishedBy">{{ detail.publishedBy }} · {{ formatDateTime(detail.publishedAt, true) }}</span>
            <span v-else>未发布</span>
          </el-descriptions-item>
          <el-descriptions-item label="停用">
            <span v-if="detail.disabledBy">{{ detail.disabledBy }} · {{ formatDateTime(detail.disabledAt, true) }}</span>
            <span v-else>—</span>
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.verifyMessage" label="联调说明" :span="2">
            <span class="error-text">{{ detail.verifyMessage }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <div class="section-head">
          <h2 class="section-title">编排步骤</h2>
          <span class="section-hint">按调用顺序配置：技能版本、读取资料、输出去向</span>
          <el-button v-if="editable(detail.status)" size="small" @click="addStep">添加步骤</el-button>
        </div>

        <template v-if="editable(detail.status)">
          <div v-if="stepDrafts.length === 0" class="state-block">暂无步骤，请点击「添加步骤」</div>
          <div v-for="(step, index) in stepDrafts" :key="index" class="step-editor">
            <span class="step-no">#{{ step.stepOrder }}</span>
            <el-input v-model="step.skillCode" class="step-grid" placeholder="技能编码" />
            <el-input v-model="step.skillVersion" class="step-version" placeholder="版本" />
            <el-input v-model="step.inputSource" class="step-grid" placeholder="读取资料" />
            <el-input v-model="step.outputTarget" class="step-grid" placeholder="输出去向" />
            <el-button link type="danger" @click="removeStep(index)">删除</el-button>
          </div>
          <div class="action-row">
            <el-button type="primary" :loading="busy" @click="doSaveSteps">保存步骤</el-button>
            <span class="action-hint">保存或修改步骤后编排回到草稿，需要重新联调</span>
          </div>
        </template>
        <el-table v-else :data="detail.steps" size="small">
          <el-table-column prop="stepOrder" label="顺序" width="60" />
          <el-table-column prop="skillCode" label="技能编码" min-width="140" />
          <el-table-column prop="skillVersion" label="版本" width="70" />
          <el-table-column prop="inputSource" label="读取资料" min-width="130" />
          <el-table-column prop="outputTarget" label="输出去向" min-width="130" />
        </el-table>

        <el-table v-if="verifyResult" :data="verifyResult.checks" size="small" class="checks-table">
          <el-table-column prop="stepOrder" label="步骤" width="60" />
          <el-table-column label="核对结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.success ? 'success' : 'danger'" effect="light" size="small">
                {{ row.success ? '通过' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="读取资料 / 输出去向" min-width="160">
            <template #default="{ row }">{{ row.inputSource }} → {{ row.outputTarget }}</template>
          </el-table-column>
          <el-table-column label="输出 / 原因" min-width="200">
            <template #default="{ row }">
              <pre v-if="row.output" class="output-pre">{{ row.output }}</pre>
              <span v-else class="error-text">{{ row.errorMessage }}</span>
            </template>
          </el-table-column>
        </el-table>

        <el-table v-if="runResult" :data="runResult.steps" size="small" class="checks-table">
          <el-table-column prop="stepOrder" label="步骤" width="60" />
          <el-table-column label="结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.success ? 'success' : 'danger'" effect="light" size="small">
                {{ row.success ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="outputTarget" label="输出去向" min-width="130" />
          <el-table-column label="输出 / 原因" min-width="200">
            <template #default="{ row }">
              <pre v-if="row.output" class="output-pre">{{ row.output }}</pre>
              <span v-else class="error-text">{{ row.errorCode }}：{{ row.errorMessage }}</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="action-panel">
          <div class="action-row">
            <span class="action-hint">联调 / 测试人</span>
            <el-input v-model="tester" class="operator-input" />
            <el-button
              type="primary"
              :disabled="!editable(detail.status)"
              :loading="busy"
              @click="doVerify"
            >
              联调
            </el-button>
          </div>
          <div class="action-row">
            <span class="action-hint">发布 / 停用人</span>
            <el-input v-model="publisher" class="operator-input" />
            <el-button
              type="primary"
              :disabled="detail.status !== 'VERIFIED'"
              :loading="busy"
              @click="doPublish"
            >
              发布
            </el-button>
            <el-button
              :disabled="detail.status !== 'PUBLISHED' && detail.status !== 'VERIFIED'"
              :loading="busy"
              @click="doDisable"
            >
              停用
            </el-button>
            <span class="action-hint">测试权与发布权独立，发布人不能与联调测试人相同</span>
          </div>
          <div class="action-row">
            <span class="action-hint">调用测试</span>
            <el-input v-model="bizId" class="operator-input" placeholder="业务编号" />
            <el-button :disabled="detail.status !== 'PUBLISHED'" :loading="busy" @click="doInvoke">
              发起调用
            </el-button>
            <span class="action-hint">停用后不能接收新调用</span>
          </div>
        </div>
      </template>
    </el-drawer>

    <el-dialog v-model="createOpen" title="新建编排" width="520px">
      <div class="create-form">
        <label class="form-item">
          <span class="form-label">编排编码</span>
          <el-input v-model="createForm.workflowCode" placeholder="如 LESSON_PLAN_FLOW" />
        </label>
        <label class="form-item">
          <span class="form-label">名称</span>
          <el-input v-model="createForm.name" placeholder="如 备课检查编排" />
        </label>
        <label class="form-item">
          <span class="form-label">用途</span>
          <el-input v-model="createForm.purpose" placeholder="如 教案检查后给出修改建议" />
        </label>
        <label class="form-item">
          <span class="form-label">业务流程</span>
          <el-input v-model="createForm.scene" placeholder="如 课程维护、备课" />
        </label>
        <div v-if="createError" class="state-error form-error">{{ createError }}</div>
      </div>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreate">创建草稿</el-button>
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

.workflow-table {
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

.section-head {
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
  flex: 1;
}

.step-editor {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
}

.step-no {
  flex: 0 0 28px;
  font-size: 12px;
  color: var(--zx-soft);
}

.step-grid {
  flex: 1;
}

.step-version {
  width: 80px;
  flex: 0 0 80px;
}

.checks-table {
  margin-top: 12px;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
}

.action-hint {
  font-size: 12px;
  color: var(--zx-soft);
}

.operator-input {
  width: 130px;
}

.action-panel {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--zx-line);
}

.output-pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 12px;
  line-height: 18px;
}

.error-text {
  color: #b42318;
  font-size: 12px;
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
  flex: 0 0 68px;
  font-size: 13px;
  color: var(--zx-soft);
}

.form-error {
  padding: 8px 12px;
  border-radius: 6px;
  font-size: 12px;
}
</style>
