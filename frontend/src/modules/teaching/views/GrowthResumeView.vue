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

function statusType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'PASSED') return 'success';
  if (status === 'SUBMITTED') return 'warning';
  if (status === 'RETURNED') return 'danger';
  return 'info';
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
  <section class="growth-page">
    <header class="page-head">
      <div>
        <h2>成长履历</h2>
        <p class="page-sub">
          老师确认的课程进度与每份已提交作品并列展示；每版提交保留原件、审核意见与补交结果，草稿不会出现在履历中。
        </p>
      </div>
    </header>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="hint" />

    <div v-if="!isStudent" class="lookup">
      <el-input
        v-model="studentId"
        placeholder="输入学生编号（如 3001）"
        data-test="growth-student-id"
        style="max-width: 260px"
        @keyup.enter="load"
      />
      <el-button type="primary" :loading="loading" data-test="growth-load" @click="load">
        查看成长履历
      </el-button>
    </div>

    <div v-if="resume" class="block" data-test="growth-resume">
      <p class="who">
        {{ resume.studentName ?? resume.studentId }}（学生 {{ resume.studentId }}） · 班级 {{ resume.classId }}
      </p>

      <h3>课程进度</h3>
      <el-table v-if="resume.progress.length > 0" :data="resume.progress" size="small">
        <el-table-column label="课程版本" width="200">
          <template #default="{ row }">
            {{ row.courseVersionName ?? row.courseVersionId ?? '—' }}
          </template>
        </el-table-column>
        <el-table-column label="老师确认" width="120">
          <template #default="{ row }">
            <el-tag :type="row.learned ? 'success' : 'info'">{{ row.learned ? '已学' : '未确认已学' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="确认时间" width="220">
          <template #default="{ row }">{{ row.learnedAt ?? '—' }}</template>
        </el-table-column>
        <el-table-column label="确认老师">
          <template #default="{ row }">{{ row.confirmedByName ?? row.confirmedBy ?? '—' }}</template>
        </el-table-column>
      </el-table>
      <p v-else class="empty">暂无老师确认的课程进度</p>

      <h3>已提交作品</h3>
      <p v-if="resume.works.length === 0" class="empty">暂无已提交作品</p>
      <article v-for="work in resume.works" :key="work.submissionId" class="work" data-test="growth-work">
        <div class="work-head">
          <strong>{{ work.batchNo ?? work.batchId }}</strong>
          <span class="work-title">{{ work.batchTitle }}</span>
          <el-tag size="small" type="info">V{{ work.versionNo }}</el-tag>
          <el-tag size="small" :type="statusType(work.status)">{{ statusLabel(work.status) }}</el-tag>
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
          <el-tag size="small" :type="review.decision === 'PASSED' ? 'success' : 'danger'">
            {{ review.decision === 'PASSED' ? '通过' : '退回' }} · 第 {{ review.roundNo }} 轮
          </el-tag>
          <span>{{ review.comment }}</span>
          <span v-if="review.requiredFix" class="empty">需补齐：{{ review.requiredFix }}</span>
          <span class="empty">{{ review.reviewerName ?? review.reviewerId }} · {{ review.reviewedAt }}</span>
          <el-tag v-if="review.superseded" size="small" type="info">已被改判取代</el-tag>
        </div>
        <p v-if="work.reviews.length === 0" class="empty">该版本暂无审核结论</p>
      </article>
    </div>
  </section>
</template>

<style scoped>
.growth-page {
  max-width: 1040px;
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

.lookup {
  display: flex;
  align-items: center;
  gap: 12px;
  margin: 16px 0;
}

.block {
  margin-top: 16px;
}

.who {
  font-weight: 600;
}

.work {
  margin-top: 16px;
  padding: 12px 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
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

.empty {
  color: var(--zx-soft);
  font-size: 13px;
}
</style>
