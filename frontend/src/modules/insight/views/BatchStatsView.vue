<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  fetchBatchStudents,
  fetchBatchStatistics,
  fetchBatches,
  fetchImprovementTodos,
  fetchStudentDetail,
} from '../api/batchStats';
import type {
  BatchStatistics,
  BatchSummary,
  ImprovementPage,
  ImprovementProgress,
  ImprovementTask,
  StudentDetail,
  StudentPage,
  StudentRow,
  StudentStatus,
} from '../types';
import {
  STATUS_LABELS,
  STATUS_TAG_TYPES,
  formatDateTime,
  formatMinutes,
  formatPercent,
  formatRateDetail,
} from '../utils/format';

type StatusFilter = StudentStatus | '';

const IMPROVEMENT_PROGRESS_LABELS: Record<ImprovementProgress, string> = {
  PENDING_EVIDENCE: '待老师提交落实说明',
  PENDING_CLOSE: '已提交落实说明，待管理者办结',
};

const IMPROVEMENT_PROGRESS_TAG_TYPES: Record<ImprovementProgress, 'primary' | 'warning'> = {
  PENDING_EVIDENCE: 'primary',
  PENDING_CLOSE: 'warning',
};

const batches = ref<BatchSummary[]>([]);
const batchesLoading = ref(false);
const batchesError = ref('');
const selectedBatchId = ref('');

const stats = ref<BatchStatistics | null>(null);
const statsLoading = ref(false);
const statsError = ref('');

const statusFilter = ref<StatusFilter>('');
const keywordInput = ref('');
const appliedKeyword = ref('');
const page = ref(1);
const pageSize = ref(10);
const studentPage = ref<StudentPage | null>(null);
const studentsLoading = ref(false);
const studentsError = ref('');

const detailOpen = ref(false);
const detailRow = ref<StudentRow | null>(null);
const detail = ref<StudentDetail | null>(null);
const detailLoading = ref(false);
const detailError = ref('');

const improvements = ref<ImprovementPage | null>(null);
const improvementsLoading = ref(false);
const improvementsError = ref('');
const improvementFilters = reactive({ classId: '', courseVersionId: '', batchId: '' });
const improvementPage = ref(1);
const improvementPageSize = ref(10);
const improvementDetailOpen = ref(false);
const improvementDetail = ref<ImprovementTask | null>(null);
const improvementPanel = ref<HTMLElement | null>(null);

const improvementCounts = computed(
  () => improvements.value?.counts ?? { open: 0, pendingEvidence: 0, pendingClose: 0 },
);
const improvementOptions = computed(
  () => improvements.value?.options ?? { classes: [], courses: [], batches: [] },
);
const improvementTotal = computed(() => improvements.value?.total ?? 0);

const statusTabs = computed<{ value: StatusFilter; label: string; count: number }[]>(() => {
  const s = stats.value;
  return [
    { value: '', label: '全部', count: s?.receivedCount ?? 0 },
    { value: 'PENDING_SUBMIT', label: STATUS_LABELS.PENDING_SUBMIT, count: s?.pendingSubmitCount ?? 0 },
    { value: 'PENDING_REVIEW', label: STATUS_LABELS.PENDING_REVIEW, count: s?.pendingReviewCount ?? 0 },
    { value: 'RETURNED', label: STATUS_LABELS.RETURNED, count: s?.returnedCount ?? 0 },
    { value: 'PASSED', label: STATUS_LABELS.PASSED, count: s?.passedCount ?? 0 },
  ];
});

const selectedBatch = computed(
  () => batches.value.find((batch) => batch.batchId === selectedBatchId.value) ?? null,
);
const hasNoReceivers = computed(() => stats.value !== null && stats.value.receivedCount === 0);
const totalStudents = computed(() => studentPage.value?.total ?? 0);

function messageOf(error: unknown): string {
  return error instanceof Error && error.message ? error.message : '请求失败，请稍后重试';
}

function statusLabel(status: StudentStatus): string {
  return STATUS_LABELS[status];
}

function statusTagType(status: StudentStatus): 'info' | 'primary' | 'warning' | 'success' {
  return STATUS_TAG_TYPES[status];
}

function improvementProgressLabel(progress: ImprovementProgress): string {
  return IMPROVEMENT_PROGRESS_LABELS[progress];
}

function improvementProgressTagType(progress: ImprovementProgress): 'primary' | 'warning' {
  return IMPROVEMENT_PROGRESS_TAG_TYPES[progress];
}

function joinOrDash(values: string[]): string {
  return values.length > 0 ? values.join('、') : '—';
}

async function loadBatches(): Promise<void> {
  batchesLoading.value = true;
  batchesError.value = '';
  try {
    const list = await fetchBatches();
    batches.value = list;
    const exists = list.some((batch) => batch.batchId === selectedBatchId.value);
    if (!exists && list.length > 0) {
      selectedBatchId.value = list[0].batchId;
      await loadBatchData();
    } else if (!exists) {
      selectedBatchId.value = '';
      stats.value = null;
      studentPage.value = null;
    }
  } catch (error) {
    batchesError.value = messageOf(error);
  } finally {
    batchesLoading.value = false;
  }
}

async function loadBatchData(): Promise<void> {
  if (!selectedBatchId.value) {
    return;
  }
  statusFilter.value = '';
  keywordInput.value = '';
  appliedKeyword.value = '';
  page.value = 1;
  await Promise.all([loadStats(), loadStudents()]);
}

async function loadStats(): Promise<void> {
  if (!selectedBatchId.value) {
    return;
  }
  statsLoading.value = true;
  statsError.value = '';
  try {
    stats.value = await fetchBatchStatistics(selectedBatchId.value);
  } catch (error) {
    statsError.value = messageOf(error);
  } finally {
    statsLoading.value = false;
  }
}

async function loadStudents(): Promise<void> {
  if (!selectedBatchId.value) {
    return;
  }
  studentsLoading.value = true;
  studentsError.value = '';
  try {
    studentPage.value = await fetchBatchStudents(selectedBatchId.value, {
      status: statusFilter.value === '' ? undefined : statusFilter.value,
      keyword: appliedKeyword.value || undefined,
      page: page.value,
      pageSize: pageSize.value,
    });
  } catch (error) {
    studentsError.value = messageOf(error);
  } finally {
    studentsLoading.value = false;
  }
}

function onBatchChange(): void {
  void loadBatchData();
}

function selectStatus(status: StatusFilter): void {
  statusFilter.value = status;
  page.value = 1;
  void loadStudents();
}

function applyKeyword(): void {
  appliedKeyword.value = keywordInput.value.trim();
  page.value = 1;
  void loadStudents();
}

function resetFilters(): void {
  keywordInput.value = '';
  appliedKeyword.value = '';
  statusFilter.value = '';
  page.value = 1;
  void loadStudents();
}

function onPageChange(nextPage: number): void {
  page.value = nextPage;
  void loadStudents();
}

async function openDetail(row: StudentRow): Promise<void> {
  detailOpen.value = true;
  detailRow.value = row;
  detail.value = null;
  detailError.value = '';
  detailLoading.value = true;
  try {
    detail.value = await fetchStudentDetail(selectedBatchId.value, row.studentId);
  } catch (error) {
    detailError.value = messageOf(error);
  } finally {
    detailLoading.value = false;
  }
}

function retryDetail(): void {
  if (detailRow.value) {
    void openDetail(detailRow.value);
  }
}

async function loadImprovements(): Promise<void> {
  improvementsLoading.value = true;
  improvementsError.value = '';
  try {
    improvements.value = await fetchImprovementTodos({
      classId: improvementFilters.classId || undefined,
      courseVersionId: improvementFilters.courseVersionId || undefined,
      batchId: improvementFilters.batchId || undefined,
      page: improvementPage.value,
      pageSize: improvementPageSize.value,
    });
  } catch (error) {
    improvementsError.value = messageOf(error);
  } finally {
    improvementsLoading.value = false;
  }
}

function onImprovementFilterChange(): void {
  improvementPage.value = 1;
  void loadImprovements();
}

function resetImprovementFilters(): void {
  improvementFilters.classId = '';
  improvementFilters.courseVersionId = '';
  improvementFilters.batchId = '';
  improvementPage.value = 1;
  void loadImprovements();
}

function onImprovementPageChange(nextPage: number): void {
  improvementPage.value = nextPage;
  void loadImprovements();
}

function openImprovementDetail(task: ImprovementTask): void {
  improvementDetail.value = task;
  improvementDetailOpen.value = true;
}

function focusImprovements(): void {
  improvementPanel.value?.scrollIntoView?.({ behavior: 'smooth', block: 'start' });
}

onMounted(() => {
  void loadBatches();
  void loadImprovements();
});
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">批次统计</h1>
    <p class="page__lede">班级、批次、学生维度的提交与审核情况。</p>
  </header>


  <section class="page">
    <div class="page-head">
      <div class="title-row">
        <h1 class="page-title">作业批次统计</h1>
        <el-tag v-if="stats?.simulated" type="warning" effect="plain" size="small">
          样例数据（模拟）
        </el-tag>
      </div>
      <div class="batch-picker">
        <label class="field-label" for="batch-select">作业批次</label>
        <el-select
          id="batch-select"
          v-model="selectedBatchId"
          placeholder="选择作业批次"
          class="batch-select"
          :loading="batchesLoading"
          @change="onBatchChange"
        >
          <el-option
            v-for="batch in batches"
            :key="batch.batchId"
            :label="`${batch.className} · ${batch.batchName}（${batch.receivedCount} 人）`"
            :value="batch.batchId"
          />
        </el-select>
      </div>
    </div>

    <div v-if="batchesError" class="state-block state-error">
      <span>批次加载失败：{{ batchesError }}</span>
      <el-button size="small" @click="loadBatches">重试</el-button>
    </div>

    <template v-else>
      <div v-if="selectedBatch" class="batch-meta">
        <span>{{ stats?.className ?? selectedBatch.className }}</span>
        <span class="meta-dot">·</span>
        <span>{{ stats?.courseName ?? selectedBatch.courseName }}</span>
        <span class="meta-dot">·</span>
        <span>截止 {{ formatDateTime(stats?.deadline ?? selectedBatch.deadline, true) }}</span>
      </div>

      <div v-if="statsError" class="state-block state-error">
        <span>统计加载失败：{{ statsError }}</span>
        <el-button size="small" @click="loadStats">重试</el-button>
      </div>
      <div v-else-if="statsLoading && !stats" class="state-block">正在加载统计…</div>

      <div v-else-if="stats" class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">接收人数</div>
          <div class="stat-value">{{ stats.receivedCount }}<span class="stat-unit">人</span></div>
          <div class="stat-hint">本批下发名单去重</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">提交人次</div>
          <div class="stat-value">{{ stats.submissionCount }}<span class="stat-unit">次</span></div>
          <div class="stat-hint">含补交 {{ stats.resubmissionCount }} 次</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">提交人数</div>
          <div class="stat-value">{{ stats.submittedCount }}<span class="stat-unit">人</span></div>
          <div class="stat-hint">补交不重复计人</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">提交率</div>
          <div class="stat-value">{{ formatPercent(stats.submitRate) }}</div>
          <div class="stat-hint">{{ formatRateDetail(stats.submitRate) }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">通过率</div>
          <div class="stat-value">{{ formatPercent(stats.passRate) }}</div>
          <div class="stat-hint">{{ formatRateDetail(stats.passRate) }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">首次批改耗时</div>
          <div class="stat-value">{{ formatMinutes(stats.firstReview.averageMinutes) }}</div>
          <div class="stat-hint">
            已批 {{ stats.firstReview.reviewedStudentCount }} 人 · 待审核
            {{ stats.firstReview.pendingReviewCount }} 人未计入
          </div>
        </div>
      </div>

      <div v-if="stats && hasNoReceivers" class="state-block">
        暂无数据：本批次尚未下发接收人，提交率与通过率不计算
      </div>

      <div v-else-if="stats" class="panel">
        <div class="status-tabs" role="tablist" aria-label="按状态筛选名单">
          <button
            v-for="tab in statusTabs"
            :key="tab.value"
            type="button"
            role="tab"
            class="status-tab"
            :class="{ active: statusFilter === tab.value }"
            :aria-selected="statusFilter === tab.value"
            @click="selectStatus(tab.value)"
          >
            {{ tab.label }}
            <span class="status-count">{{ tab.count }}</span>
          </button>
        </div>

        <div class="query-bar">
          <label class="field-label" for="keyword-input">姓名或学号</label>
          <el-input
            id="keyword-input"
            v-model="keywordInput"
            class="keyword-input"
            placeholder="输入姓名或学号"
            clearable
            @keyup.enter="applyKeyword"
          />
          <el-button type="primary" @click="applyKeyword">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
        </div>

        <div v-if="studentsError" class="state-block state-error">
          <span>名单加载失败：{{ studentsError }}</span>
          <el-button size="small" @click="loadStudents">重试</el-button>
        </div>

        <template v-else>
          <el-table
            v-loading="studentsLoading"
            :data="studentPage?.items ?? []"
            class="student-table"
            empty-text="未找到匹配的学生"
          >
            <el-table-column prop="studentNo" label="学号" width="120" />
            <el-table-column prop="studentName" label="姓名" width="110" />
            <el-table-column label="状态" width="110">
              <template #default="{ row }">
                <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="最新版本" width="100">
              <template #default="{ row }">
                {{ row.latestVersionNo ? `v${row.latestVersionNo}` : '—' }}
              </template>
            </el-table-column>
            <el-table-column label="提交次数" width="96">
              <template #default="{ row }">{{ row.submissionCount }}</template>
            </el-table-column>
            <el-table-column label="最近提交" width="140">
              <template #default="{ row }">{{ formatDateTime(row.lastSubmittedAt) }}</template>
            </el-table-column>
            <el-table-column label="首次批改时间" width="140">
              <template #default="{ row }">{{ formatDateTime(row.firstReviewDecidedAt) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openDetail(row)">查看</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pager-row">
            <span class="pager-total">共 {{ totalStudents }} 条</span>
            <el-pagination
              v-if="totalStudents > pageSize"
              background
              layout="prev, pager, next"
              :current-page="page"
              :page-size="pageSize"
              :total="totalStudents"
              @current-change="onPageChange"
            />
          </div>
        </template>
      </div>
    </template>

    <div class="panel todo-panel">
      <div class="todo-row" aria-label="管理待办">
        <div class="todo-title">管理待办</div>
        <div class="todo-cards">
          <template v-if="stats">
            <button type="button" class="todo-card" @click="selectStatus('PENDING_REVIEW')">
              <span class="todo-label">待批</span>
              <span class="todo-value">{{ stats.pendingReviewCount }}<span class="stat-unit">人</span></span>
              <span class="todo-hint">当前批次待审核 · 点击看名单</span>
            </button>
            <div class="todo-card todo-card-static">
              <span class="todo-label">补交</span>
              <span class="todo-value">{{ stats.resubmissionCount }}<span class="stat-unit">次</span></span>
              <span class="todo-hint">当前批次退回后重新提交 · 单列，不计入改进</span>
            </div>
          </template>
          <button type="button" class="todo-card" @click="focusImprovements">
            <span class="todo-label">改进</span>
            <span class="todo-value">{{ improvementCounts.open }}<span class="stat-unit">项</span></span>
            <span class="todo-hint">未办结改进任务（独立于批次统计，按下方改进筛选统计）· 点击看名单</span>
          </button>
        </div>
      </div>
      <p v-if="!stats" class="improvement-rule improvement-degrade-hint">
        当前无法读取批次统计（{{ batchesError || statsError || '暂无批次' }}），已跳过待批/补交统计；「改进」待办来自丙02 未办结问题，仍可按班级、课程筛选查看。
      </p>
    </div>

    <section ref="improvementPanel" class="panel improvement-panel">
      <div class="improvement-head">
        <div class="improvement-title-row">
          <h2 class="section-title">管理待办 · 改进</h2>
          <el-tag type="danger" effect="plain" size="small">未办结 {{ improvementCounts.open }} 项</el-tag>
        </div>
        <div class="improvement-counts">
          <span>待老师提交落实说明 <strong>{{ improvementCounts.pendingEvidence }}</strong></span>
          <span class="meta-dot">·</span>
          <span>已提交待管理者办结 <strong>{{ improvementCounts.pendingClose }}</strong></span>
        </div>
      </div>
      <p class="improvement-rule">
        口径：丙02 教学监督里已指派、老师尚未提交落实说明或管理者尚未办结的改进任务；已办结（含无需改进直接结束）不计入，已办结后重新指派回未办结状态时仍计入「改进」。补交（乙侧退回后重新提交）在批次统计中单列，不计入改进，两者不重复统计。
      </p>

      <div class="query-bar improvement-filters">
        <label class="field-label" for="improvement-class">班级</label>
        <el-select
          id="improvement-class"
          v-model="improvementFilters.classId"
          clearable
          placeholder="全部班级"
          class="improvement-select"
          @change="onImprovementFilterChange"
        >
          <el-option
            v-for="option in improvementOptions.classes"
            :key="option.id"
            :label="option.label"
            :value="option.id"
          />
        </el-select>
        <label class="field-label" for="improvement-course">课程</label>
        <el-select
          id="improvement-course"
          v-model="improvementFilters.courseVersionId"
          clearable
          placeholder="全部课程"
          class="improvement-select"
          @change="onImprovementFilterChange"
        >
          <el-option
            v-for="option in improvementOptions.courses"
            :key="option.id"
            :label="option.label"
            :value="option.id"
          />
        </el-select>
        <label class="field-label" for="improvement-batch">批次</label>
        <el-select
          id="improvement-batch"
          v-model="improvementFilters.batchId"
          clearable
          placeholder="全部批次"
          class="improvement-select improvement-select-wide"
          @change="onImprovementFilterChange"
        >
          <el-option
            v-for="option in improvementOptions.batches"
            :key="option.id"
            :label="option.label"
            :value="option.id"
          />
        </el-select>
        <el-button @click="resetImprovementFilters">重置</el-button>
      </div>

      <div v-if="improvementsError" class="state-block state-error">
        <span>改进待办加载失败：{{ improvementsError }}</span>
        <el-button size="small" @click="loadImprovements">重试</el-button>
      </div>

      <template v-else>
        <el-table
          v-loading="improvementsLoading"
          :data="improvements?.items ?? []"
          class="student-table"
          empty-text="暂无未办结的改进任务"
        >
          <el-table-column prop="title" label="改进问题" min-width="180" />
          <el-table-column label="负责老师" width="140">
            <template #default="{ row }">
              {{ row.teacherName }}
              <span v-if="row.teacherName !== row.teacherId" class="cell-sub">（{{ row.teacherId }}）</span>
            </template>
          </el-table-column>
          <el-table-column prop="scopeLabel" label="关联范围" width="180" />
          <el-table-column label="班级" width="130">
            <template #default="{ row }">{{ joinOrDash(row.classNames) }}</template>
          </el-table-column>
          <el-table-column label="课程" width="140">
            <template #default="{ row }">{{ joinOrDash(row.courseNames) }}</template>
          </el-table-column>
          <el-table-column label="进度" width="200">
            <template #default="{ row }">
              <el-tag :type="improvementProgressTagType(row.progress)" size="small">
                {{ improvementProgressLabel(row.progress) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="最近更新" width="140">
            <template #default="{ row }">{{ formatDateTime(row.updatedAt) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openImprovementDetail(row)">查看</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager-row">
          <span class="pager-total">共 {{ improvementTotal }} 条</span>
          <el-pagination
            v-if="improvementTotal > improvementPageSize"
            background
            layout="prev, pager, next"
            :current-page="improvementPage"
            :page-size="improvementPageSize"
            :total="improvementTotal"
            @current-change="onImprovementPageChange"
          />
        </div>
      </template>
    </section>

    <el-drawer
      v-model="improvementDetailOpen"
      :title="improvementDetail ? `改进任务 · ${improvementDetail.title}` : '改进任务'"
      size="480px"
    >
      <template v-if="improvementDetail">
        <div class="detail-head">
          <span class="detail-name">{{ improvementDetail.title }}</span>
          <el-tag :type="improvementProgressTagType(improvementDetail.progress)" size="small">
            {{ improvementProgressLabel(improvementDetail.progress) }}
          </el-tag>
        </div>
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="负责老师">
            {{ improvementDetail.teacherName }}（{{ improvementDetail.teacherId }}）
          </el-descriptions-item>
          <el-descriptions-item label="关联范围">{{ improvementDetail.scopeLabel }}</el-descriptions-item>
          <el-descriptions-item label="班级">{{ joinOrDash(improvementDetail.classNames) }}</el-descriptions-item>
          <el-descriptions-item label="课程">{{ joinOrDash(improvementDetail.courseNames) }}</el-descriptions-item>
          <el-descriptions-item label="关联原记录">
            {{ improvementDetail.recordType }} · {{ improvementDetail.recordRef }}
          </el-descriptions-item>
          <el-descriptions-item label="改进要求">{{ improvementDetail.requirement }}</el-descriptions-item>
          <el-descriptions-item label="问题说明">
            {{ improvementDetail.description || '—' }}
          </el-descriptions-item>
          <el-descriptions-item v-if="improvementDetail.followUpReason" label="继续跟进原因">
            {{ improvementDetail.followUpReason }}
          </el-descriptions-item>
          <el-descriptions-item label="指派时间">
            {{ formatDateTime(improvementDetail.createdAt, true) }}
          </el-descriptions-item>
          <el-descriptions-item label="最近更新">
            {{ formatDateTime(improvementDetail.updatedAt, true) }}
          </el-descriptions-item>
        </el-descriptions>
        <p class="improvement-drawer-hint">
          老师提交落实说明与管理者办结在「教学监督与改进」中办理；A16 只查看负责人与进度，不代办结。
        </p>
      </template>
    </el-drawer>

    <el-drawer
      v-model="detailOpen"
      :title="detailRow ? `提交记录 · ${detailRow.studentName}` : '提交记录'"
      size="480px"
    >
      <div v-if="detailError" class="state-block state-error">
        <span>提交记录加载失败：{{ detailError }}</span>
        <el-button size="small" @click="retryDetail">重试</el-button>
      </div>
      <div v-else-if="detailLoading" class="state-block">正在加载提交记录…</div>
      <div v-else-if="detail">
        <div class="detail-head">
          <span class="detail-name">{{ detail.studentName }}</span>
          <span class="detail-no">{{ detail.studentNo }}</span>
          <el-tag :type="statusTagType(detail.status)" size="small">{{ statusLabel(detail.status) }}</el-tag>
        </div>
        <p v-if="detail.versions.length === 0" class="detail-empty">该学生尚未提交任何版本。</p>
        <el-timeline v-else>
          <el-timeline-item
            v-for="version in detail.versions"
            :key="version.versionNo"
            :timestamp="formatDateTime(version.submittedAt, true)"
            placement="top"
          >
            <div class="version-title">v{{ version.versionNo }} 提交</div>
            <template v-if="version.review">
              <el-tag :type="version.review.result === 'PASSED' ? 'success' : 'warning'" size="small">
                {{ version.review.result === 'PASSED' ? '已通过' : '退回修改' }}
              </el-tag>
              <span class="review-time">{{ formatDateTime(version.review.decidedAt, true) }}</span>
              <p v-if="version.review.comment" class="review-comment">意见：{{ version.review.comment }}</p>
            </template>
            <el-tag v-else type="primary" size="small">待审核</el-tag>
          </el-timeline-item>
        </el-timeline>
      </div>
    </el-drawer>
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
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.page-title {
  margin: 0;
  font-size: 24px;
  line-height: 32px;
  font-weight: 650;
  color: var(--zx-ink);
}

.batch-picker {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-select {
  width: 340px;
}

.field-label {
  font-size: 13px;
  color: var(--zx-soft);
  white-space: nowrap;
}

.batch-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--zx-soft);
  font-size: 13px;
}

.meta-dot {
  color: #aab4c8;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(176px, 1fr));
  gap: 12px;
}

.stat-card {
  background: var(--zx-paper);
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  padding: 14px 16px;
}

.stat-label {
  font-size: 12px;
  color: var(--zx-soft);
}

.stat-value {
  margin-top: 4px;
  font-size: 24px;
  line-height: 32px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  color: var(--zx-ink);
}

.stat-unit {
  margin-left: 4px;
  font-size: 13px;
  font-weight: 400;
  color: var(--zx-soft);
}

.stat-hint {
  margin-top: 4px;
  font-size: 12px;
  line-height: 16px;
  color: var(--zx-soft);
}

.panel {
  background: var(--zx-paper);
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  padding: 16px 20px 20px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.status-tabs {
  display: flex;
  gap: 4px;
  border-bottom: 1px solid var(--zx-line);
  flex-wrap: wrap;
}

.status-tab {
  appearance: none;
  border: none;
  background: transparent;
  padding: 8px 12px;
  font-size: 14px;
  line-height: 20px;
  color: var(--zx-soft);
  cursor: pointer;
  border-bottom: 2px solid transparent;
  margin-bottom: -1px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.status-tab:hover {
  color: var(--zx-brand);
}

.status-tab.active {
  color: var(--zx-brand);
  font-weight: 600;
  border-bottom-color: var(--zx-brand);
}

.status-tab:focus-visible {
  outline: 3px solid #1551cd;
  outline-offset: 2px;
  border-radius: 4px;
}

.status-count {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--zx-soft);
}

.status-tab.active .status-count {
  color: var(--zx-brand);
}

.query-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.keyword-input {
  width: 220px;
}

.pager-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.pager-total {
  font-size: 13px;
  color: var(--zx-soft);
}

.state-block {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 20px;
  background: var(--zx-paper);
  border: 1px dashed var(--zx-line);
  border-radius: 8px;
  color: var(--zx-soft);
}

.state-error {
  border-color: #f3b6bd;
  color: #aa2834;
  background: #fff5f6;
}

.detail-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 16px;
}

.detail-name {
  font-size: 16px;
  font-weight: 600;
}

.detail-no {
  font-size: 13px;
  color: var(--zx-soft);
  font-variant-numeric: tabular-nums;
}

.version-title {
  font-weight: 600;
  margin-bottom: 4px;
}

.review-time {
  margin-left: 8px;
  font-size: 12px;
  color: var(--zx-soft);
}

.review-comment {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 20px;
  color: var(--zx-soft);
}

.detail-empty {
  color: var(--zx-soft);
}

.todo-row {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.todo-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--zx-ink);
  white-space: nowrap;
}

.todo-cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: 10px;
  flex: 1;
}

.todo-card {
  appearance: none;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 10px 14px;
  background: var(--zx-paper);
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  text-align: left;
  font: inherit;
  color: var(--zx-ink);
  cursor: pointer;
}

.todo-card:hover:not(.todo-card-static) {
  border-color: var(--zx-brand);
}

.todo-card:focus-visible {
  outline: 3px solid #1551cd;
  outline-offset: 2px;
}

.todo-card-static {
  cursor: default;
}

.todo-label {
  font-size: 12px;
  color: var(--zx-soft);
}

.todo-value {
  font-size: 20px;
  line-height: 28px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  color: var(--zx-ink);
}

.todo-hint {
  font-size: 12px;
  line-height: 16px;
  color: var(--zx-soft);
}

.improvement-panel {
  gap: 10px;
}

.improvement-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.improvement-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.section-title {
  margin: 0;
  font-size: 16px;
  line-height: 24px;
  font-weight: 650;
  color: var(--zx-ink);
}

.improvement-counts {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--zx-soft);
}

.improvement-counts strong {
  color: var(--zx-ink);
  font-variant-numeric: tabular-nums;
}

.improvement-rule {
  margin: 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--zx-soft);
}

.improvement-select {
  width: 180px;
}

.improvement-select-wide {
  width: 240px;
}

.cell-sub {
  font-size: 12px;
  color: var(--zx-soft);
}

.improvement-drawer-hint {
  margin-top: 12px;
  font-size: 12px;
  line-height: 18px;
  color: var(--zx-soft);
}
</style>
