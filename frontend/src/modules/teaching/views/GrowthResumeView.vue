<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useAuthStore } from '@/modules/platform/stores/auth';
import { fetchGrowthResume, fetchMyGrowthResume } from '../api/teaching';
import type { GrowthResumeView, GrowthWorkView } from '../types';

const auth = useAuthStore();
const isStudent = computed(() => auth.user?.activeRole === 'STUDENT');
const studentId = ref('');
const resume = ref<GrowthResumeView | null>(null);
const error = ref('');
const loading = ref(false);

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: string): string {
  if (status === 'SUBMITTED') return '待审核';
  if (status === 'RETURNED') return '已退回';
  if (status === 'PASSED') return '已通过';
  return status;
}

function statusTag(status: string): string {
  if (status === 'PASSED') return 'tag--ok';
  if (status === 'SUBMITTED') return 'tag--warn';
  if (status === 'RETURNED') return 'tag--alert';
  return '';
}

function itemContent(work: GrowthWorkView, index: number): string {
  const item = work.items[index];
  if (item.textContent) return item.textContent;
  if (item.fileId) return `文件编号：${item.fileId}`;
  if (item.externalUrl) return item.externalUrl;
  return '未填写';
}

async function load(): Promise<void> {
  error.value = '';
  loading.value = true;
  try {
    if (isStudent.value) {
      resume.value = await fetchMyGrowthResume();
    } else if (studentId.value.trim()) {
      resume.value = await fetchGrowthResume(studentId.value.trim());
    } else {
      resume.value = null;
    }
  } catch (err) {
    error.value = messageOf(err);
    resume.value = null;
  } finally {
    loading.value = false;
  }
}

onMounted(load);
</script>

<template>
  <div class="page">
    <header class="page__head">
      <h1 class="page__title">成长履历</h1>
      <p class="page__lede">
        老师确认的课程进度与每份已提交作品并列展示；每版提交保留原件、审核意见与补交结果，草稿不会出现在履历中。
      </p>
    </header>

    <div v-if="error" class="banner banner--error" role="alert">{{ error }}</div>

    <section v-if="!isStudent" class="panel">
      <div class="lookup">
        <label class="field">
          <span class="field__label">学生编号</span>
          <input
            v-model="studentId"
            placeholder="如 3001"
            data-test="growth-student-id"
            @keyup.enter="load"
          />
        </label>
        <button type="button" class="btn btn--primary" :disabled="loading" data-test="growth-load" @click="load">
          查看成长履历
        </button>
      </div>
    </section>

    <template v-if="resume">
      <section class="panel" data-test="growth-resume">
        <p class="who">
          {{ resume.studentName ?? resume.studentId }}（学生 {{ resume.studentId }}） · 班级 {{ resume.classId }}
        </p>

        <h2 class="sub-title">课程进度</h2>
        <table v-if="resume.progress.length > 0" class="data-table">
          <thead>
            <tr>
              <th>课程版本</th>
              <th>老师确认</th>
              <th>确认时间</th>
              <th>确认老师</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="(row, idx) in resume.progress" :key="row.courseVersionId ?? row.courseVersionName ?? idx">
              <td>{{ row.courseVersionName ?? row.courseVersionId ?? '—' }}</td>
              <td><span class="tag" :class="row.learned ? 'tag--ok' : ''">{{ row.learned ? '已学' : '未确认已学' }}</span></td>
              <td class="mono">{{ row.learnedAt ?? '—' }}</td>
              <td>{{ row.confirmedByName ?? row.confirmedBy ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty">暂无老师确认的课程进度。</p>

        <h2 class="sub-title">已提交作品</h2>
        <p v-if="resume.works.length === 0" class="empty">暂无已提交作品。</p>
        <article v-for="work in resume.works" :key="work.submissionId" class="work" data-test="growth-work">
          <div class="work-head">
            <strong>{{ work.batchNo ?? work.batchId }}</strong>
            <span class="work-title">{{ work.batchTitle }}</span>
            <span class="tag">V{{ work.versionNo }}</span>
            <span class="tag" :class="statusTag(work.status)">{{ statusLabel(work.status) }}</span>
            <span class="empty">提交 {{ work.submittedAt }}</span>
            <span class="empty">授课老师 {{ work.teacherName ?? work.teacherId ?? '—' }}</span>
          </div>

          <p v-if="work.summary" class="summary">{{ work.summary }}</p>
          <p v-if="work.branchUrl && !work.snapshotSaved" class="empty">
            分支：{{ work.branchUrl }}（{{ work.snapshotNote ?? '未留存代码快照' }}）
          </p>
          <p v-else-if="work.branchUrl" class="empty">分支：{{ work.branchUrl }}</p>

          <ul class="items">
            <li v-for="(item, index) in work.items" :key="`${work.submissionId}-${index}`">
              <span class="item-name">{{ item.itemName ?? item.itemCode ?? item.itemType }}</span>
              <span class="empty">{{ itemContent(work, index) }}</span>
            </li>
          </ul>

          <div v-for="review in work.reviews" :key="review.reviewId" class="review">
            <span class="tag" :class="review.decision === 'PASSED' ? 'tag--ok' : 'tag--alert'">
              {{ review.decision === 'PASSED' ? '通过' : '退回' }} · 第 {{ review.roundNo }} 轮
            </span>
            <span>{{ review.comment }}</span>
            <span v-if="review.requiredFix" class="empty">需补齐：{{ review.requiredFix }}</span>
            <span class="empty">{{ review.reviewerName ?? review.reviewerId }} · {{ review.reviewedAt }}</span>
            <span v-if="review.superseded" class="tag">已被改判取代</span>
          </div>
          <p v-if="work.reviews.length === 0" class="empty">该版本暂无审核结论。</p>
        </article>
      </section>
    </template>
  </div>
</template>

<style scoped>
.sub-title {
  margin: 18px 0 10px;
  font-size: 15px;
}

.lookup {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.who {
  margin: 0 0 4px;
  font-weight: 600;
}

.work {
  margin-top: 16px;
  padding: 12px 16px;
  border: 1px solid var(--zx-line);
  border-radius: 4px;
  background: var(--zx-paper);
}

.work-head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.work-title {
  font-weight: 600;
}

.summary {
  margin: 8px 0;
}

.items {
  margin: 8px 0;
  padding-left: 18px;
}

.item-name {
  margin-right: 8px;
  font-weight: 600;
}

.review {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 6px;
  font-size: 13px;
}
</style>
