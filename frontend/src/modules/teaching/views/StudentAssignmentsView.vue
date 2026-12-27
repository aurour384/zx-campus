<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ApiRequestError } from '@/api/http';
import { fetchMyAssignments, fetchMyProgress, fetchSubmissionDetail, submitAssignment } from '../api/teaching';
import type { MyAssignmentView, StudentProgressView, SubmissionDetailView, SubmissionReceiptView } from '../types';

const assignments = ref<MyAssignmentView[]>([]);
const selectedId = ref('');
const progress = ref<StudentProgressView | null>(null);
const receipt = ref<SubmissionReceiptView | null>(null);
const detail = ref<SubmissionDetailView | null>(null);
const error = ref('');
const notice = ref('');
const submitting = ref(false);

const form = reactive({ summary: '', repoUrl: '', branchUrl: '' });
const answers = reactive<Record<string, { textContent: string; fileId: string; externalUrl: string }>>({});

const selected = computed(() => assignments.value.find((item) => item.batchId === selectedId.value) ?? null);

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: string | null): string {
  if (status === 'SUBMITTED') return '待审核';
  if (status === 'RETURNED') return '已退回';
  if (status === 'PASSED') return '已通过';
  return '未提交';
}

function statusType(status: string | null): 'success' | 'warning' | 'info' | 'danger' {
  if (status === 'PASSED') return 'success';
  if (status === 'SUBMITTED') return 'warning';
  if (status === 'RETURNED') return 'danger';
  return 'info';
}

function resetAnswers(assignment: MyAssignmentView): void {
  Object.keys(answers).forEach((key) => delete answers[key]);
  for (const item of assignment.items) {
    answers[item.batchItemId] = { textContent: '', fileId: '', externalUrl: '' };
  }
  form.summary = '';
  form.repoUrl = '';
  form.branchUrl = '';
  receipt.value = null;
  error.value = '';
}

async function loadDetail(): Promise<void> {
  const submissionId = selected.value?.mySubmissionId;
  if (!selected.value || !submissionId) {
    detail.value = null;
    return;
  }
  try {
    detail.value = await fetchSubmissionDetail(selected.value.batchId, submissionId);
  } catch {
    detail.value = null;
  }
}

async function loadAll(): Promise<void> {
  try {
    assignments.value = await fetchMyAssignments();
    if (!selectedId.value && assignments.value.length > 0) {
      selectedId.value = assignments.value[0].batchId;
      resetAnswers(assignments.value[0]);
    }
    progress.value = await fetchMyProgress();
    await loadDetail();
  } catch (err) {
    error.value = messageOf(err);
  }
}

function choose(batchId: string): void {
  selectedId.value = batchId;
  const assignment = assignments.value.find((item) => item.batchId === batchId);
  if (assignment) {
    resetAnswers(assignment);
    void loadDetail();
  }
}

async function submit(): Promise<void> {
  if (!selected.value) return;
  submitting.value = true;
  error.value = '';
  notice.value = '';
  try {
    const items = selected.value.items
      .map((item) => {
        const answer = answers[item.batchItemId];
        const payload: { batchItemId: string; textContent?: string; fileId?: string; externalUrl?: string } = {
          batchItemId: item.batchItemId,
        };
        if (answer.textContent.trim()) payload.textContent = answer.textContent.trim();
        if (answer.fileId.trim()) payload.fileId = answer.fileId.trim();
        if (answer.externalUrl.trim()) payload.externalUrl = answer.externalUrl.trim();
        return payload;
      })
      .filter((item) => item.textContent || item.fileId || item.externalUrl);

    receipt.value = await submitAssignment(selected.value.batchId, {
      summary: form.summary.trim() || undefined,
      repoUrl: form.repoUrl.trim() || undefined,
      branchUrl: form.branchUrl.trim() || undefined,
      items,
    });
    notice.value = `提交成功：第 ${receipt.value.versionNo} 版，状态待审核`;
    assignments.value = await fetchMyAssignments();
    await loadDetail();
  } catch (err) {
    // 缺项时后端返回缺项清单；用交付项名称提示，表单内容保留，补填后可直接再次提交。
    if (err instanceof ApiRequestError && err.code === 'MISSING_REQUIRED_ITEMS' && err.missingItemCodes.length > 0) {
      const names = err.missingItemCodes.map(
        (code) => selected.value?.items.find((item) => item.itemCode === code)?.itemName ?? code,
      );
      error.value = `缺少必交项：${names.join('、')}。已填内容已保留，补填后可直接再次提交。`;
    } else {
      error.value = messageOf(err);
    }
  } finally {
    submitting.value = false;
  }
}

onMounted(loadAll);
</script>

<template>
  <section class="student-page">
    <header class="page-head">
      <div>
        <h2>我的课程与作业</h2>
        <p class="page-sub">提交后返回版本与待审状态；只记录分支地址时不会声称已留存代码快照。</p>
      </div>
      <el-tag :type="progress?.learned ? 'success' : 'info'" size="large">
        课程{{ progress?.learned ? '已学' : '未确认已学' }}
      </el-tag>
    </header>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="hint" />
    <el-alert v-if="notice" :title="notice" type="success" show-icon :closable="false" class="hint" />

    <h3>待交作业</h3>
    <el-table :data="assignments" size="small" @row-click="(row: MyAssignmentView) => choose(row.batchId)">
      <el-table-column prop="batchNo" label="批次号" width="180" />
      <el-table-column prop="title" label="任务" />
      <el-table-column prop="dueAt" label="截止时间" width="230" />
      <el-table-column label="我的状态" width="120">
        <template #default="{ row }">
          <el-tag :type="statusType(row.mySubmissionStatus)">{{ statusLabel(row.mySubmissionStatus) }}</el-tag>
        </template>
      </el-table-column>
    </el-table>
    <p v-if="assignments.length === 0" class="empty">暂无待交作业</p>

    <div v-if="selected" class="block">
      <h3>{{ selected.title }}</h3>
      <p class="task">{{ selected.taskDescription }}</p>

      <el-alert
        class="hint"
        type="info"
        :closable="false"
        title="代码项目使用老师提供的仓库，学生在个人分支开发并提交分支地址；平台只记录地址，不声称留存当时的代码快照。"
      />

      <el-alert
        v-if="selected.reviewDecision === 'RETURNED'"
        class="hint"
        type="error"
        :closable="false"
        data-test="returned-review"
        :title="`老师已退回：${selected.reviewComment ?? ''}`"
      />
      <p v-if="selected.reviewRequiredFix" class="empty" data-test="required-fix">
        需补齐：{{ selected.reviewRequiredFix }}
      </p>
      <el-alert
        v-if="selected.reviewDecision === 'PASSED'"
        class="hint"
        type="success"
        :closable="false"
        title="该批次已通过，无需再提交；下方仍可回看历史版本与审核意见。"
      />

      <el-form label-width="120px">
        <el-form-item label="提交说明">
          <el-input v-model="form.summary" type="textarea" :rows="2" placeholder="本次完成情况，可空" />
        </el-form-item>
        <el-form-item label="个人仓库">
          <el-input v-model="form.repoUrl" placeholder="https://github.com/... 不能与老师参考仓库相同" />
        </el-form-item>
        <el-form-item label="个人分支">
          <el-input v-model="form.branchUrl" placeholder="https://github.com/.../tree/feat/student-3001" />
        </el-form-item>
      </el-form>

      <h4>交付清单</h4>
      <div v-for="item in selected.items" :key="item.batchItemId" class="item-block">
        <div class="item-title">
          <span>{{ item.itemName }}（{{ item.itemCode }}）</span>
          <el-tag :type="item.required ? 'danger' : 'info'" size="small">
            {{ item.required ? '必交' : '选交' }}
          </el-tag>
        </div>
        <el-input
          v-if="item.itemType === 'TEXT'"
          v-model="answers[item.batchItemId].textContent"
          type="textarea"
          :rows="3"
          placeholder="填写文本内容"
        />
        <el-input
          v-else-if="item.itemType === 'FILE'"
          v-model="answers[item.batchItemId].fileId"
          placeholder="丁05 文件编号（字符串，如 1001）；文件上传接入前仅按编号登记"
        />
        <el-input
          v-else
          v-model="answers[item.batchItemId].externalUrl"
          placeholder="https:// 链接或仓库/分支地址"
        />
      </div>

      <el-button type="primary" :loading="submitting" data-test="submit-assignment" @click="submit">
        {{ selected.canResubmit ? `补交第 ${(selected.myVersionNo ?? 0) + 1} 版` : '提交作业' }}
      </el-button>

      <div v-if="detail" class="block" data-test="version-history">
        <h4>版本与审核意见</h4>
        <div v-for="version in detail.versions" :key="version.submissionId" class="version-row">
          <div class="version-head">
            <el-tag
              size="small"
              :type="version.status === 'PASSED' ? 'success' : version.status === 'RETURNED' ? 'danger' : 'warning'"
            >
              V{{ version.versionNo }} · {{ statusLabel(version.status) }}
            </el-tag>
            <span class="empty">{{ version.submittedAt }}</span>
          </div>
          <p v-if="version.reviews.length === 0" class="empty">该版本暂无审核结论</p>
          <div v-for="review in version.reviews" :key="review.reviewId" class="review-row">
            <el-tag size="small" :type="review.decision === 'PASSED' ? 'success' : 'danger'">
              {{ review.decision === 'PASSED' ? '通过' : '退回' }} · 第 {{ review.roundNo }} 轮
            </el-tag>
            <span class="review-text">{{ review.comment }}</span>
            <span v-if="review.requiredFix" class="empty">需补齐：{{ review.requiredFix }}</span>
            <span class="empty">{{ review.reviewerName ?? review.reviewerId }} · {{ review.reviewedAt }}</span>
            <el-tag v-if="review.supersededByReviewId" size="small" type="info">已被改判取代</el-tag>
          </div>
        </div>
      </div>

      <div v-if="receipt" class="receipt">
        <h4>提交回执</h4>
        <p>提交编号：{{ receipt.submissionId }} · 版本：V{{ receipt.versionNo }} · 状态：{{ statusLabel(receipt.status) }}</p>
        <p>提交时间：{{ receipt.submittedAt }}</p>
        <p>快照：{{ receipt.snapshotSaved ? '已留存' : receipt.snapshotNote }}</p>
      </div>
    </div>
  </section>
</template>

<style scoped>
.student-page {
  max-width: 1000px;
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

.block {
  margin-top: 24px;
}

.task {
  color: var(--zx-soft);
  white-space: pre-wrap;
}

.item-block {
  margin-bottom: 12px;
}

.item-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-weight: 600;
}

.receipt {
  margin-top: 16px;
  padding: 12px 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
  font-size: 13px;
}

.empty {
  color: var(--zx-soft);
  font-size: 13px;
}

.version-row {
  padding: 8px 0;
  border-bottom: 1px dashed var(--zx-line);
}

.version-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.review-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
}

.review-text {
  font-size: 13px;
}
</style>
