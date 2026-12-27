<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useAuthStore } from '@/modules/platform/stores/auth';
import { ElMessage } from 'element-plus';
import {
  createTeachingIssue,
  fetchEvidenceReferences,
  fetchTeachingIssueDetail,
  fetchTeachingIssues,
  reviewTeachingIssue,
  submitTeachingEvidence,
  type EvidenceReference,
} from '../api/teachingSupervision';
import type {
  CreateTeachingIssuePayload,
  EvidenceOutcome,
  ReviewTeachingIssuePayload,
  TeachingIssue,
  TeachingIssueStatus,
} from '../types';
import { formatDateTime } from '../utils/format';

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger';

const STATUS_LABELS: Record<TeachingIssueStatus, string> = {
  ASSIGNED: '待改进',
  EVIDENCE_SUBMITTED: '已提交证据，待核对',
  CLOSED: '已办结',
};

const STATUS_TAG_TYPES: Record<TeachingIssueStatus, TagType> = {
  ASSIGNED: 'primary',
  EVIDENCE_SUBMITTED: 'warning',
  CLOSED: 'success',
};

const OUTCOME_LABELS: Record<EvidenceOutcome, string> = {
  PENDING: '待核对',
  ACCEPTED: '核对通过',
  NOT_ACCEPTED: '继续跟进',
};

const OUTCOME_TAG_TYPES: Record<EvidenceOutcome, TagType> = {
  PENDING: 'info',
  ACCEPTED: 'success',
  NOT_ACCEPTED: 'warning',
};

const EVIDENCE_TYPE_LABELS: Record<string, string> = {
  REVISED_LESSON_PLAN: '修订教案',
  LESSON_RECORD: '后续授课记录',
  TUTORING_NOTE: '辅导说明',
};

const SCOPE_LABELS: Record<string, string> = {
  COURSE_VERSION: '课程版本',
  CLASS: '班级',
  TEACHING_SESSION: '排课场次',
  TEACHER: '老师',
  COURSE: '课程（旧）',
  STUDENT: '学生（旧）',
};

/** 甲侧主数据引用口径（甲 12/25 对接说明）：scopeType 推荐 4 类；另保留后端兼容的历史入口，供历史数据筛选。 */
const SCOPE_OPTIONS = [
  { value: 'COURSE_VERSION', label: '课程版本' },
  { value: 'CLASS', label: '班级' },
  { value: 'TEACHING_SESSION', label: '排课场次' },
  { value: 'TEACHER', label: '老师' },
  { value: 'COURSE', label: '课程（旧入口）' },
  { value: 'STUDENT', label: '学生（旧入口）' },
];

const RECORD_LABELS: Record<string, string> = {
  COURSE_VERSION: '课程版本',
  OUTLINE_ITEM: '目录项',
  TRAINING_PLAN: '培养计划',
  LESSON_PREP: '备课包（教案包）',
  LESSON_MATERIAL: '教案资料版本',
  RESOURCE: '教学资源',
  CLASS: '班级',
  TEACHING_SESSION: '排课场次',
  LESSON_PLAN: '教案（旧）',
  TEACHING_RECORD: '授课记录（旧）',
  SUBMISSION_VERSION: '提交版本',
  FEEDBACK: '反馈',
  SESSION_RECORD: '场次记录（旧）',
};

const RECORD_OPTIONS = [
  { value: 'COURSE_VERSION', label: RECORD_LABELS.COURSE_VERSION },
  { value: 'OUTLINE_ITEM', label: RECORD_LABELS.OUTLINE_ITEM },
  { value: 'TRAINING_PLAN', label: RECORD_LABELS.TRAINING_PLAN },
  { value: 'LESSON_PREP', label: RECORD_LABELS.LESSON_PREP },
  { value: 'LESSON_MATERIAL', label: RECORD_LABELS.LESSON_MATERIAL },
  { value: 'RESOURCE', label: RECORD_LABELS.RESOURCE },
  { value: 'CLASS', label: RECORD_LABELS.CLASS },
  { value: 'TEACHING_SESSION', label: RECORD_LABELS.TEACHING_SESSION },
  { value: 'SUBMISSION_VERSION', label: RECORD_LABELS.SUBMISSION_VERSION },
  { value: 'FEEDBACK', label: RECORD_LABELS.FEEDBACK },
];

/** 乙侧证据引用下拉的取值：referenceNo 直接写入 recordRef / evidenceRef。 */
const refs = ref<EvidenceReference[]>([]);
const refsLoading = ref(false);
const refsError = ref('');
const createRefNo = ref('');
const evidenceRefNo = ref('');

async function loadEvidenceReferences(): Promise<void> {
  if (refsLoading.value) {
    return;
  }
  refsLoading.value = true;
  refsError.value = '';
  try {
    refs.value = await fetchEvidenceReferences({ limit: 50 });
  } catch (err) {
    refsError.value = messageOf(err);
  } finally {
    refsLoading.value = false;
  }
}

function evidenceRefLabel(item: EvidenceReference): string {
  const title = item.title ? ` · ${item.title}` : '';
  return `${item.referenceNo}（${recordLabel(item.recordType)}）${title}`;
}

function applyCreateReference(): void {
  const picked = refs.value.find((item) => item.referenceNo === createRefNo.value);
  if (picked) {
    createForm.recordType = picked.recordType;
    createForm.recordRef = picked.referenceNo;
  }
}

function applyEvidenceReference(): void {
  if (evidenceRefNo.value) {
    evidenceForm.evidenceRef = evidenceRefNo.value;
  }
}

function recordLabel(value: string): string {
  return RECORD_LABELS[value] ?? value;
}

const CLOSE_TYPE_LABELS: Record<string, string> = {
  IMPROVED: '已办结（改进完成）',
  NO_IMPROVEMENT: '无需改进，直接结束',
};

const auth = useAuthStore();
const isAdmin = computed(() => auth.user?.activeRole === 'ADMIN');

const issues = ref<TeachingIssue[]>([]);
const loading = ref(false);
const error = ref('');
const filters = reactive<{ scopeType: string; scopeRef: string; teacherId: string; status: TeachingIssueStatus | '' }>({
  scopeType: '',
  scopeRef: '',
  teacherId: '',
  status: '',
});

const createOpen = ref(false);
const createSubmitting = ref(false);
const createError = ref('');
const createForm = reactive({
  scopeType: 'COURSE_VERSION',
  scopeRef: '',
  title: '',
  description: '',
  recordType: 'LESSON_PREP',
  recordRef: '',
  teacherId: '',
  requirement: '',
  operator: 'supervisor-01',
});

const detailOpen = ref(false);
const detail = ref<TeachingIssue | null>(null);
const detailLoading = ref(false);
const detailError = ref('');
const busy = ref(false);

const evidenceForm = reactive({
  evidenceType: 'REVISED_LESSON_PLAN',
  evidenceRef: '',
  description: '',
  operator: 'teacher-01',
});

const reviewOperator = ref('supervisor-01');
const reviewNote = ref('');

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: TeachingIssueStatus): string {
  return STATUS_LABELS[status];
}

function statusTagType(status: TeachingIssueStatus): TagType {
  return STATUS_TAG_TYPES[status];
}

function outcomeLabel(outcome: EvidenceOutcome): string {
  return OUTCOME_LABELS[outcome];
}

function outcomeTagType(outcome: EvidenceOutcome): TagType {
  return OUTCOME_TAG_TYPES[outcome];
}

function evidenceTypeLabel(type: string): string {
  return EVIDENCE_TYPE_LABELS[type] ?? type;
}

function scopeLabel(scope: string): string {
  return SCOPE_LABELS[scope] ?? scope;
}

function closeTypeLabel(type: string | null): string {
  return type ? CLOSE_TYPE_LABELS[type] ?? type : '—';
}

async function loadIssues(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    issues.value = await fetchTeachingIssues({
      scopeType: filters.scopeType,
      scopeRef: filters.scopeRef.trim(),
      teacherId: filters.teacherId.trim(),
      status: filters.status,
    });
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

function resetFilters(): void {
  filters.scopeType = '';
  filters.scopeRef = '';
  filters.teacherId = '';
  filters.status = '';
  void loadIssues();
}

async function loadDetail(id: number): Promise<void> {
  detailLoading.value = true;
  detailError.value = '';
  try {
    detail.value = await fetchTeachingIssueDetail(id);
  } catch (err) {
    detailError.value = messageOf(err);
  } finally {
    detailLoading.value = false;
  }
}

async function openDetail(row: TeachingIssue): Promise<void> {
  detailOpen.value = true;
  detail.value = null;
  evidenceForm.evidenceRef = '';
  evidenceForm.description = '';
  evidenceRefNo.value = '';
  reviewNote.value = '';
  void loadEvidenceReferences();
  await loadDetail(row.id);
}

function openCreate(): void {
  createError.value = '';
  createRefNo.value = '';
  createOpen.value = true;
  void loadEvidenceReferences();
}

async function submitCreate(): Promise<void> {
  if (!createForm.scopeRef.trim() || !createForm.title.trim() || !createForm.recordRef.trim()
    || !createForm.teacherId.trim() || !createForm.requirement.trim() || !createForm.operator.trim()) {
    createError.value = '档案对象、标题、关联原记录、负责老师、改进要求、指派人不能为空';
    return;
  }
  createSubmitting.value = true;
  createError.value = '';
  const payload: CreateTeachingIssuePayload = {
    scopeType: createForm.scopeType,
    scopeRef: createForm.scopeRef.trim(),
    title: createForm.title.trim(),
    description: createForm.description.trim() || undefined,
    recordType: createForm.recordType,
    recordRef: createForm.recordRef.trim(),
    teacherId: createForm.teacherId.trim(),
    requirement: createForm.requirement.trim(),
    operator: createForm.operator.trim(),
  };
  try {
    const created = await createTeachingIssue(payload);
    ElMessage.success('已指派改进要求');
    createOpen.value = false;
    await loadIssues();
    detailOpen.value = true;
    detail.value = created;
  } catch (err) {
    createError.value = messageOf(err);
  } finally {
    createSubmitting.value = false;
  }
}

async function doSubmitEvidence(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!evidenceForm.evidenceRef.trim() || !evidenceForm.operator.trim()) {
    ElMessage.error('请填写证据引用与提交人');
    return;
  }
  busy.value = true;
  try {
    detail.value = await submitTeachingEvidence(detail.value.id, {
      evidenceType: evidenceForm.evidenceType,
      evidenceRef: evidenceForm.evidenceRef.trim(),
      description: evidenceForm.description.trim() || undefined,
      operator: evidenceForm.operator.trim(),
    });
    evidenceForm.evidenceRef = '';
    evidenceForm.description = '';
    evidenceRefNo.value = '';
    ElMessage.success('已提交证据，等待管理者核对（不会自动办结）');
    await loadIssues();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

async function doReview(decision: ReviewTeachingIssuePayload['decision']): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!reviewOperator.value.trim()) {
    ElMessage.error('请填写复核人');
    return;
  }
  busy.value = true;
  try {
    detail.value = await reviewTeachingIssue(detail.value.id, {
      operator: reviewOperator.value.trim(),
      decision,
      note: reviewNote.value.trim() || undefined,
    });
    reviewNote.value = '';
    ElMessage.success(decision === 'CLOSE' ? '已办结' : decision === 'CONTINUE_FOLLOW_UP' ? '已继续跟进' : '已直接结束查阅');
    await loadIssues();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    busy.value = false;
  }
}

onMounted(() => {
  void loadIssues();
});
</script>

<template>
  <section class="page">
    <div class="page-head">
      <div class="title-row">
        <h1 class="page-title">教学监督与改进</h1>
        <el-tag type="success" effect="plain" size="small">已接入乙侧证据引用（TR-*）</el-tag>
      </div>
      <el-button v-if="isAdmin" type="primary" @click="openCreate">新建问题</el-button>
    </div>

    <div class="filter-bar">
      <el-select v-model="filters.scopeType" class="filter-select" clearable placeholder="教学档案入口">
        <el-option label="全部入口" value="" />
        <el-option v-for="item in SCOPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-input v-model="filters.scopeRef" class="filter-input" placeholder="甲侧主数据 id（如 4001 / 1001 / 5003 / 2001）" clearable @keyup.enter="loadIssues" />
      <el-input v-model="filters.teacherId" class="filter-input" placeholder="负责老师账号" clearable @keyup.enter="loadIssues" />
      <el-select v-model="filters.status" class="filter-select" clearable placeholder="处理状态">
        <el-option label="全部状态" value="" />
        <el-option v-for="(label, value) in STATUS_LABELS" :key="value" :label="label" :value="value" />
      </el-select>
      <el-button type="primary" :loading="loading" @click="loadIssues">查询</el-button>
      <el-button @click="resetFilters">重置</el-button>
    </div>

    <div v-if="error" class="state-block state-error">
      <span>问题列表加载失败：{{ error }}</span>
      <el-button size="small" @click="loadIssues">重试</el-button>
    </div>
    <div v-else-if="loading && issues.length === 0" class="state-block">正在加载问题列表…</div>
    <el-table v-else v-loading="loading" :data="issues" class="issue-table" empty-text="暂无问题记录">
      <el-table-column label="问题" min-width="180">
        <template #default="{ row }">
          <div class="cell-main">{{ row.title }}</div>
          <div class="cell-sub">{{ row.description ?? '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="教学档案入口" width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ scopeLabel(row.scopeType) }}</div>
          <div class="cell-sub">{{ row.scopeRef }}</div>
        </template>
      </el-table-column>
      <el-table-column label="关联原记录" min-width="170">
        <template #default="{ row }">
          <div class="cell-main">{{ recordLabel(row.recordType) }} · {{ row.recordType }}</div>
          <div class="cell-sub">{{ row.recordRef }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="teacherId" label="负责老师" width="110" />
      <el-table-column label="状态" width="150">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" effect="light">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="证据" width="70">
        <template #default="{ row }">{{ row.evidences.length }}</template>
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

    <el-drawer v-model="detailOpen" size="760px" :title="detail ? `问题 #${detail.id} · ${detail.title}` : '问题详情'">
      <div v-if="detailLoading && !detail" class="state-block">正在加载详情…</div>
      <div v-else-if="detailError" class="state-block state-error">
        <span>详情加载失败：{{ detailError }}</span>
        <el-button size="small" @click="detail && loadDetail(detail.id)">重试</el-button>
      </div>
      <template v-else-if="detail">
        <el-descriptions :column="2" border class="detail-desc">
          <el-descriptions-item label="状态">
            <el-tag :type="statusTagType(detail.status)" effect="light">{{ statusLabel(detail.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="负责老师">{{ detail.teacherId }}</el-descriptions-item>
          <el-descriptions-item label="教学档案入口">{{ scopeLabel(detail.scopeType) }} · {{ detail.scopeRef }}</el-descriptions-item>
          <el-descriptions-item label="关联原记录">{{ recordLabel(detail.recordType) }}（{{ detail.recordType }}） · {{ detail.recordRef }}</el-descriptions-item>
          <el-descriptions-item label="指派管理者">{{ detail.createdBy }}</el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ formatDateTime(detail.createdAt, true) }}</el-descriptions-item>
          <el-descriptions-item label="改进要求" :span="2">{{ detail.requirement }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.followUpReason" label="继续跟进原因" :span="2">
            {{ detail.followUpReason }}
          </el-descriptions-item>
          <el-descriptions-item v-if="detail.closedBy" label="办结确认">{{ detail.closedBy }} · {{ formatDateTime(detail.closedAt, true) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.closedBy" label="办结方式">{{ closeTypeLabel(detail.closeType) }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.closeNote" label="办结记录" :span="2">{{ detail.closeNote }}</el-descriptions-item>
        </el-descriptions>

        <div class="section-head">
          <h2 class="section-title">改进证据</h2>
          <span class="section-hint">老师提交的教案修订、授课记录或辅导说明；提交后不自动办结</span>
        </div>
        <el-table :data="detail.evidences" size="small" empty-text="暂无改进证据">
          <el-table-column label="类型" width="110">
            <template #default="{ row }">{{ evidenceTypeLabel(row.evidenceType) }}</template>
          </el-table-column>
          <el-table-column prop="evidenceRef" label="引用" min-width="140" />
          <el-table-column prop="description" label="说明" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">{{ row.description ?? '—' }}</template>
          </el-table-column>
          <el-table-column prop="submittedBy" label="提交人" width="100" />
          <el-table-column label="复核结果" width="100">
            <template #default="{ row }">
              <el-tag :type="outcomeTagType(row.outcome)" effect="light" size="small">{{ outcomeLabel(row.outcome) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="提交时间" width="140">
            <template #default="{ row }">{{ formatDateTime(row.submittedAt, true) }}</template>
          </el-table-column>
        </el-table>

        <template v-if="detail.status !== 'CLOSED'">
          <div class="action-block">
            <h3 class="action-title">提交改进证据（老师）</h3>
            <div class="action-row">
              <el-select v-model="evidenceForm.evidenceType" class="evidence-select">
                <el-option v-for="(label, value) in EVIDENCE_TYPE_LABELS" :key="value" :label="label" :value="value" />
              </el-select>
              <el-select v-model="evidenceRefNo" class="ref-select" clearable filterable :loading="refsLoading"
                placeholder="从乙侧证据引用选择（可选）" @change="applyEvidenceReference">
                <el-option v-for="item in refs" :key="item.referenceNo" :label="evidenceRefLabel(item)" :value="item.referenceNo" />
              </el-select>
              <el-input v-model="evidenceForm.evidenceRef" class="flex-input" placeholder="记录或文件引用，如 lesson-plan-v2" />
              <el-input v-model="evidenceForm.operator" class="operator-input" placeholder="提交老师" />
            </div>
            <div class="action-row">
              <el-input v-model="evidenceForm.description" class="flex-input" placeholder="落实说明（可选）" />
              <el-button type="primary" :loading="busy" @click="doSubmitEvidence">提交证据</el-button>
            </div>
          </div>

          <div v-if="isAdmin" class="action-block">
            <h3 class="action-title">管理者核对</h3>
            <div class="action-row">
              <el-input v-model="reviewOperator" class="operator-input" placeholder="复核人账号" />
              <el-input v-model="reviewNote" class="flex-input" placeholder="办结记录 / 继续跟进原因 / 无需改进说明" />
            </div>
            <div class="action-row">
              <el-button type="primary" :loading="busy" @click="doReview('CLOSE')">核对办结</el-button>
              <el-button :loading="busy" @click="doReview('CONTINUE_FOLLOW_UP')">继续跟进</el-button>
              <el-button :loading="busy" @click="doReview('CLOSE_NO_IMPROVEMENT')">无需改进，直接结束</el-button>
            </div>
            <div class="action-hint">
              办结需已有老师提交的证据；继续跟进必须填写原因并保留上次证据；已提交证据后不能按无需改进直接结束
            </div>
          </div>
        </template>
      </template>
    </el-drawer>

    <el-dialog v-model="createOpen" title="新建问题并指派改进" width="600px">
      <div class="create-form">
        <label class="form-item">
          <span class="form-label">档案入口</span>
          <el-select v-model="createForm.scopeType" class="scope-select">
            <el-option v-for="item in SCOPE_OPTIONS" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-input v-model="createForm.scopeRef" class="flex-input" placeholder="甲侧主数据 id，如 4001 / 1001 / 5003 / 2001" />
        </label>
        <label class="form-item">
          <span class="form-label">问题标题</span>
          <el-input v-model="createForm.title" placeholder="如 备课提问环节不足" />
        </label>
        <label class="form-item">
          <span class="form-label">问题说明</span>
          <el-input v-model="createForm.description" placeholder="可选" />
        </label>
        <label class="form-item">
          <span class="form-label">原记录</span>
          <el-select v-model="createForm.recordType" class="scope-select">
            <el-option v-for="item in RECORD_OPTIONS" :key="item.value" :label="`${item.label} ${item.value}`" :value="item.value" />
          </el-select>
          <el-input v-model="createForm.recordRef" class="flex-input" placeholder="甲侧主数据 id 或乙侧 TR-* 编号，如 BP-20261225-001 / TR-SUBMISSION-2" />
        </label>
        <label class="form-item">
          <span class="form-label">乙侧证据引用</span>
          <el-select v-model="createRefNo" class="flex-input" clearable filterable :loading="refsLoading"
            placeholder="从乙侧提交版本/批改结论/授课记录选择（可选）" @change="applyCreateReference">
            <el-option v-for="item in refs" :key="item.referenceNo" :label="evidenceRefLabel(item)" :value="item.referenceNo" />
          </el-select>
        </label>
        <div v-if="refsError" class="state-error form-error">证据引用加载失败：{{ refsError }}</div>
        <label class="form-item">
          <span class="form-label">负责老师</span>
          <el-input v-model="createForm.teacherId" placeholder="如 teacher-01" />
        </label>
        <label class="form-item">
          <span class="form-label">改进要求</span>
          <el-input v-model="createForm.requirement" placeholder="如 补充课堂提问环节的设计说明" />
        </label>
        <label class="form-item">
          <span class="form-label">指派人</span>
          <el-input v-model="createForm.operator" placeholder="管理者账号" />
        </label>
        <div v-if="createError" class="state-error form-error">{{ createError }}</div>
      </div>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreate">指派</el-button>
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
  width: 210px;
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

.issue-table {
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
}

.action-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--zx-line);
}

.action-title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.action-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.action-hint {
  font-size: 12px;
  color: var(--zx-soft);
}

.evidence-select,
.scope-select {
  width: 150px;
}

.operator-input {
  width: 140px;
}

.flex-input {
  flex: 1;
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
