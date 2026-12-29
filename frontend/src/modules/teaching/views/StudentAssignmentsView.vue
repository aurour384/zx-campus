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

/** 最近一条被退回的作业：首页之外，学生在本页也能一眼看到「要改什么」。 */
const returnedAssignment = computed(() => {
  return (
    assignments.value
      .filter((item) => item.mySubmissionStatus === 'RETURNED')
      .slice()
      .sort((a, b) => (b.reviewedAt ?? '').localeCompare(a.reviewedAt ?? ''))[0] ?? null
  );
});

const requiredItems = computed(() => (selected.value?.items ?? []).filter((item) => item.required));

/** 必交项完成度：已填写任何一种交付内容即算完成，仅作进度提示。 */
const filledRequired = computed(() => {
  return requiredItems.value.filter((item) => {
    const answer = answers[item.batchItemId];
    return Boolean(answer && (answer.textContent || answer.fileId || answer.externalUrl));
  }).length;
});

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: string | null): string {
  if (status === 'SUBMITTED') return '待批改';
  if (status === 'RETURNED') return '需修改';
  if (status === 'PASSED') return '已通过';
  return '待提交';
}

function statusTag(status: string | null): string {
  if (status === 'PASSED') return 'tag--ok';
  if (status === 'SUBMITTED') return 'tag--warn';
  if (status === 'RETURNED') return 'tag--alert';
  return '';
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
  <div class="page">
    <header class="page__head">
      <p class="page__kicker">教学记录 · 我的作业</p>
      <h1 class="page__title">我的课程与作业</h1>
      <p class="page__lede">
        提交后返回版本与待审状态；只记录分支地址时不会声称已留存代码快照。
      </p>
      <span class="tag" :class="progress?.learned ? 'tag--ok' : ''">
        课程{{ progress?.learned ? '已学' : '未确认已学' }}
      </span>
    </header>

    <div v-if="error" class="banner banner--error" role="alert">{{ error }}</div>
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>

    <section v-if="returnedAssignment" class="return-card" data-test="return-card">
      <div class="return-card__head">
        <span class="tag tag--alert">需修改 · V{{ returnedAssignment.myVersionNo ?? 1 }}</span>
        <strong class="return-card__title">{{ returnedAssignment.title }}</strong>
        <span class="return-card__due">{{ returnedAssignment.dueAt }} 截止</span>
      </div>
      <blockquote v-if="returnedAssignment.reviewComment" class="return-card__quote">
        {{ returnedAssignment.reviewComment }}
      </blockquote>
      <p v-if="returnedAssignment.reviewRequiredFix" class="return-card__fix">
        需补齐：{{ returnedAssignment.reviewRequiredFix }}
      </p>
      <button type="button" class="btn btn--primary" @click="choose(returnedAssignment.batchId)">
        {{ selectedId === returnedAssignment.batchId ? '在下方填写补交' : '查看修改要求并补交' }}
      </button>
    </section>

    <section class="panel">
      <h2>我的作业</h2>
      <table v-if="assignments.length > 0" class="data-table">
        <thead>
          <tr>
            <th>批次号</th>
            <th>任务</th>
            <th>截止时间</th>
            <th>我的状态</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in assignments" :key="row.batchId" class="clickable" @click="choose(row.batchId)">
            <td class="mono">{{ row.batchNo }}</td>
            <td>{{ row.title }}</td>
            <td class="mono">{{ row.dueAt }}</td>
            <td><span class="tag" :class="statusTag(row.mySubmissionStatus)">{{ statusLabel(row.mySubmissionStatus) }}</span></td>
          </tr>
        </tbody>
      </table>
      <p v-else class="empty">暂无待交作业。</p>
    </section>

    <section v-if="selected" class="panel">
      <div class="panel__head">
        <h2>{{ selected.title }}</h2>
        <span class="tag" :class="statusTag(selected.mySubmissionStatus)">{{ statusLabel(selected.mySubmissionStatus) }}</span>
      </div>
      <p class="task">{{ selected.taskDescription }}</p>

      <p class="note">
        代码项目使用老师提供的仓库，学生在个人分支开发并提交分支地址；平台只记录地址，不声称留存当时的代码快照。
      </p>

      <div v-if="selected.reviewDecision === 'RETURNED'" class="banner banner--error" data-test="returned-review">
        老师已退回：{{ selected.reviewComment ?? '' }}
      </div>
      <p v-if="selected.reviewRequiredFix" class="empty" data-test="required-fix">
        需补齐：{{ selected.reviewRequiredFix }}
      </p>
      <div v-if="selected.reviewDecision === 'PASSED'" class="banner banner--ok">
        该批次已通过，无需再提交；下方仍可回看历史版本与审核意见。
      </div>

      <form class="paper-form" @submit.prevent="submit">
        <label class="field">
          <span class="field__label">提交说明</span>
          <textarea v-model="form.summary" rows="2" placeholder="本次完成情况，可空"></textarea>
        </label>
        <div class="field-row">
          <label class="field">
            <span class="field__label">个人仓库</span>
            <input v-model="form.repoUrl" placeholder="https://github.com/…（不能与老师参考仓库相同）" />
          </label>
          <label class="field">
            <span class="field__label">个人分支</span>
            <input v-model="form.branchUrl" placeholder="https://github.com/…/tree/feat/student-3001" />
          </label>
        </div>

        <h3 class="sub-title">
          交付清单
          <span v-if="requiredItems.length > 0" class="tag" :class="filledRequired === requiredItems.length ? 'tag--ok' : 'tag--warn'">
            必交 {{ filledRequired }}/{{ requiredItems.length }}
          </span>
        </h3>
        <div v-for="item in selected.items" :key="item.batchItemId" class="item-block">
          <div class="item-title">
            <span>{{ item.itemName }}（{{ item.itemCode }}）</span>
            <span class="tag" :class="item.required ? 'tag--alert' : ''">{{ item.required ? '必交' : '选交' }}</span>
          </div>
          <textarea
            v-if="item.itemType === 'TEXT'"
            v-model="answers[item.batchItemId].textContent"
            rows="3"
            placeholder="填写文本内容"
          ></textarea>
          <input
            v-else-if="item.itemType === 'FILE'"
            v-model="answers[item.batchItemId].fileId"
            placeholder="文件编号（字符串，如 1001）；文件上传接入前仅按编号登记"
          />
          <input
            v-else
            v-model="answers[item.batchItemId].externalUrl"
            placeholder="https:// 链接或仓库/分支地址"
          />
        </div>

        <button type="submit" class="btn btn--primary" :disabled="submitting" data-test="submit-assignment">
          {{ selected.canResubmit ? `补交第 ${(selected.myVersionNo ?? 0) + 1} 版` : '提交作业' }}
        </button>
      </form>

      <div v-if="detail" class="block" data-test="version-history">
        <h3 class="sub-title">版本与审核意见</h3>
        <div v-for="version in detail.versions" :key="version.submissionId" class="version-row">
          <div class="version-head">
            <span class="tag" :class="statusTag(version.status)">V{{ version.versionNo }} · {{ statusLabel(version.status) }}</span>
            <span class="empty">{{ version.submittedAt }}</span>
          </div>
          <p v-if="version.reviews.length === 0" class="empty">该版本暂无审核结论。</p>
          <div v-for="review in version.reviews" :key="review.reviewId" class="review-row">
            <span class="tag" :class="review.decision === 'PASSED' ? 'tag--ok' : 'tag--alert'">
              {{ review.decision === 'PASSED' ? '通过' : '退回' }} · 第 {{ review.roundNo }} 轮
            </span>
            <span class="review-text">{{ review.comment }}</span>
            <span v-if="review.requiredFix" class="empty">需补齐：{{ review.requiredFix }}</span>
            <span class="empty">{{ review.reviewerName ?? review.reviewerId }} · {{ review.reviewedAt }}</span>
            <span v-if="review.supersededByReviewId" class="tag">已被改判取代</span>
          </div>
        </div>
      </div>

      <div v-if="receipt" class="receipt">
        <h3 class="sub-title">提交回执</h3>
        <p>提交编号：{{ receipt.submissionId }} · 版本：V{{ receipt.versionNo }} · 状态：{{ statusLabel(receipt.status) }}</p>
        <p>提交时间：{{ receipt.submittedAt }}</p>
        <p>快照：{{ receipt.snapshotSaved ? '已留存' : receipt.snapshotNote }}</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.sub-title {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin: 18px 0 10px;
  font-size: 15px;
}

.return-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  align-items: flex-start;
  padding: 14px 16px;
  border: 1px solid var(--zx-line);
  border-left: 3px solid var(--zx-annotation);
  border-radius: var(--zx-radius-card);
  background:
    linear-gradient(100deg, var(--zx-annotation-bg) 0%, var(--zx-paper) 62%);
}

.return-card__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.return-card__title {
  color: var(--zx-ink);
  font-family: var(--zx-serif);
  font-size: 17px;
  font-weight: 600;
}

.return-card__due {
  margin-left: auto;
  color: var(--zx-due);
  font-size: 12px;
}

.return-card__quote {
  margin: 0;
  padding-left: 10px;
  border-left: 2px solid var(--zx-annotation);
  color: var(--zx-ink);
  font-size: 14px;
  line-height: 26px;
  white-space: pre-wrap;
}

.return-card__fix {
  margin: 0;
  color: var(--zx-ink);
  font-size: 13px;
}

.note {
  margin: 0 0 12px;
  padding: 8px 12px;
  border-left: 3px solid var(--zx-brand);
  background: var(--zx-tint);
  color: var(--zx-soft);
  font-size: 13px;
}

.task {
  margin: 0 0 12px;
  color: var(--zx-soft);
  white-space: pre-wrap;
}

.field-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.item-block {
  margin-bottom: 12px;
}

.item-block textarea,
.item-block input {
  width: 100%;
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
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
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

.clickable {
  cursor: pointer;
}
</style>
