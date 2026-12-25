<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ApiRequestError } from '@/api/http';
import { fetchClasses } from '@/modules/academic/api/directory';
import type { ClassView } from '@/modules/academic/types';
import {
  confirmLessonPrep,
  createLessonPrep,
  fetchLessonPrep,
  fetchLessonReviews,
  submitLessonPrep,
  uploadLessonMaterial,
} from '../api/teaching';
import type { LessonPrepMaterialView, LessonPrepReviewView, LessonPrepView } from '../types';

const MATERIAL_TYPES = [
  { value: 'LESSON_PLAN', label: '教案' },
  { value: 'DOC', label: '文档' },
  { value: 'SLIDE', label: '课件' },
  { value: 'OTHER', label: '其他' },
];

const STATUS_LABELS: Record<string, string> = {
  DRAFT: '草稿',
  SUBMITTED: '已送审',
  CONFIRMED: '已确认',
};

const classes = ref<ClassView[]>([]);
const selectedClassId = ref('');
const prep = ref<LessonPrepView | null>(null);
const allReviews = ref<LessonPrepReviewView[]>([]);
const error = ref('');
const notice = ref('');
const loading = ref(false);

const createForm = reactive({ title: '第一次备课', requiredTypes: ['LESSON_PLAN', 'SLIDE'] as string[] });
const uploadForm = reactive({ materialType: 'LESSON_PLAN', fileName: '', fileId: '' });

function labelOf(type: string): string {
  return MATERIAL_TYPES.find((item) => item.value === type)?.label ?? type;
}

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadClasses(): Promise<void> {
  classes.value = await fetchClasses();
  if (classes.value.length > 0) {
    selectedClassId.value = classes.value[0].classId;
    await loadPrep();
  }
}

async function loadPrep(): Promise<void> {
  prep.value = null;
  allReviews.value = [];
  if (!selectedClassId.value) {
    return;
  }
  loading.value = true;
  error.value = '';
  try {
    prep.value = await fetchLessonPrep(selectedClassId.value);
  } catch (err) {
    if (!(err instanceof ApiRequestError && err.code === 'PREP_NOT_FOUND')) {
      error.value = messageOf(err);
    }
  } finally {
    loading.value = false;
  }
}

async function createPrep(): Promise<void> {
  if (!selectedClassId.value) {
    error.value = '请先选择班级';
    return;
  }
  if (createForm.requiredTypes.length === 0) {
    error.value = '请至少勾选一项必交资料';
    return;
  }
  loading.value = true;
  error.value = '';
  notice.value = '';
  try {
    prep.value = await createLessonPrep({
      classId: selectedClassId.value,
      title: createForm.title.trim() || '备课包',
      requiredTypes: createForm.requiredTypes,
    });
    notice.value = '备课包已创建，可上传资料并送审';
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function uploadMaterial(): Promise<void> {
  if (!prep.value) {
    return;
  }
  if (!uploadForm.fileName.trim()) {
    error.value = '请填写资料文件名';
    return;
  }
  loading.value = true;
  error.value = '';
  notice.value = '';
  try {
    prep.value = await uploadLessonMaterial(prep.value.id, {
      materialType: uploadForm.materialType,
      fileName: uploadForm.fileName.trim(),
      fileId: uploadForm.fileId.trim() || undefined,
    });
    uploadForm.fileName = '';
    uploadForm.fileId = '';
    notice.value = '资料已上传，可继续上传或送审';
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function submitPrep(): Promise<void> {
  if (!prep.value) {
    return;
  }
  loading.value = true;
  error.value = '';
  notice.value = '';
  try {
    prep.value = await submitLessonPrep(prep.value.id);
    if (prep.value.reviews.some((review) => review.late)) {
      notice.value = '已重新送审：收到迟到建议，确认版保持不变';
    } else {
      notice.value = '已送审，请按建议核对必交资料';
    }
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function confirmPrep(): Promise<void> {
  if (!prep.value) {
    return;
  }
  loading.value = true;
  error.value = '';
  notice.value = '';
  try {
    prep.value = await confirmLessonPrep(prep.value.id);
    notice.value = '已确认归档，送审版/最新版/确认版分别可查';
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function loadAllReviews(): Promise<void> {
  if (!prep.value) {
    return;
  }
  try {
    allReviews.value = await fetchLessonReviews(prep.value.id);
  } catch (err) {
    error.value = messageOf(err);
  }
}

function snapshotName(id: string | undefined): string {
  if (!id) {
    return '—';
  }
  const material = prep.value?.materials.find((item) => item.id === id);
  return material ? material.fileName : `资料 #${id}`;
}

/** 已送审后只有补交了新材料（updatedAt > submittedAt）才允许重送，避免误触重复送审。 */
function canResubmit(): boolean {
  if (!prep.value) {
    return false;
  }
  if (prep.value.status !== 'SUBMITTED') {
    return true;
  }
  return !!prep.value.updatedAt && !!prep.value.submittedAt && prep.value.updatedAt > prep.value.submittedAt;
}

function latestList(): LessonPrepMaterialView[] {
  if (!prep.value) {
    return [];
  }
  return Object.values(prep.value.latestSnapshot);
}

onMounted(loadClasses);
</script>

<template>
  <section class="page">
    <header class="page-head">
      <div>
        <h1>备课确认</h1>
        <p class="page-sub">
          老师上传教案/课件并送审，确认后归档；送审版、最新版、确认版分别可查，迟到建议不覆盖确认版。
        </p>
      </div>
      <el-select v-model="selectedClassId" placeholder="选择班级" style="width: 220px" @change="loadPrep">
        <el-option v-for="item in classes" :key="item.classId" :label="item.name" :value="item.classId" />
      </el-select>
    </header>

    <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" />
    <el-alert v-if="notice" :title="notice" type="success" show-icon :closable="false" />

    <el-card v-if="!prep" class="block" shadow="never">
      <template #header>新建备课包</template>
      <el-form label-width="96px">
        <el-form-item label="备课标题">
          <el-input v-model="createForm.title" placeholder="如：第一次备课" />
        </el-form-item>
        <el-form-item label="必交资料">
          <el-checkbox-group v-model="createForm.requiredTypes">
            <el-checkbox v-for="item in MATERIAL_TYPES" :key="item.value" :value="item.value">
              {{ item.label }}
            </el-checkbox>
          </el-checkbox-group>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" :loading="loading" @click="createPrep">创建备课包</el-button>
        </el-form-item>
      </el-form>
    </el-card>

    <template v-else>
      <el-card class="block" shadow="never">
        <template #header>
          <div class="card-head">
            <span>{{ prep.title }}</span>
            <el-tag :type="prep.status === 'CONFIRMED' ? 'success' : prep.status === 'SUBMITTED' ? 'warning' : 'info'">
              {{ STATUS_LABELS[prep.status] ?? prep.status }}
            </el-tag>
          </div>
        </template>
        <p class="meta">
          编号 {{ prep.prepNo }} · 必交：{{ prep.requiredTypes.map(labelOf).join('、') || '未设置' }}
          <span v-if="prep.submittedAt"> · 送审时间 {{ prep.submittedAt }}</span>
          <span v-if="prep.confirmedAt"> · 确认时间 {{ prep.confirmedAt }}</span>
        </p>
        <el-button type="primary" :loading="loading" :disabled="!canResubmit()" @click="submitPrep">
          送审
        </el-button>
        <el-button
          type="success"
          :loading="loading"
          :disabled="prep.status !== 'SUBMITTED'"
          @click="confirmPrep"
        >
          确认归档
        </el-button>
      </el-card>

      <el-card class="block" shadow="never">
        <template #header>上传资料</template>
        <div class="upload-row">
          <el-select v-model="uploadForm.materialType" style="width: 140px">
            <el-option v-for="item in MATERIAL_TYPES" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-input v-model="uploadForm.fileName" placeholder="文件名，如 第一版课件.pptx" style="width: 260px" />
          <el-input v-model="uploadForm.fileId" placeholder="附件登记编号（可选，仅登记不校验文件）" style="width: 260px" />
          <el-button :loading="loading" @click="uploadMaterial">上传</el-button>
        </div>
      </el-card>

      <div class="grid">
        <el-card shadow="never">
          <template #header>最新版资料</template>
          <el-empty v-if="latestList().length === 0" description="尚未上传资料" :image-size="60" />
          <el-table v-else :data="latestList()" size="small">
            <el-table-column prop="typeLabel" label="类型" width="80" />
            <el-table-column prop="fileName" label="文件" />
            <el-table-column prop="versionNo" label="版本" width="60" />
          </el-table>
        </el-card>

        <el-card shadow="never">
          <template #header>送审版 / 确认版</template>
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item
              v-for="(materialId, type) in prep.submittedSnapshot"
              :key="`s-${type}`"
              :label="`送审 · ${labelOf(type)}`"
            >
              {{ snapshotName(materialId) }}
            </el-descriptions-item>
            <el-descriptions-item
              v-for="(materialId, type) in prep.confirmedSnapshot"
              :key="`c-${type}`"
              :label="`确认 · ${labelOf(type)}`"
            >
              {{ snapshotName(materialId) }}
            </el-descriptions-item>
          </el-descriptions>
          <el-empty
            v-if="Object.keys(prep.submittedSnapshot).length === 0 && Object.keys(prep.confirmedSnapshot).length === 0"
            description="尚未送审"
            :image-size="60"
          />
        </el-card>

        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>本轮建议</span>
              <el-button link type="primary" @click="loadAllReviews">查看历次建议</el-button>
            </div>
          </template>
          <el-empty v-if="prep.reviews.length === 0" description="暂无建议" :image-size="60" />
          <ul v-else class="review-list">
            <li v-for="review in prep.reviews" :key="review.id">
              <el-tag v-if="review.late" type="danger" size="small">迟到</el-tag>
              <el-tag type="info" size="small">{{ review.reviewType }}</el-tag>
              <span>{{ review.content }}</span>
            </li>
          </ul>
          <el-divider v-if="allReviews.length > 0" />
          <ul v-if="allReviews.length > 0" class="review-list">
            <li v-for="review in allReviews" :key="`all-${review.id}`">
              <el-tag v-if="review.late" type="danger" size="small">迟到</el-tag>
              <el-tag type="info" size="small">{{ review.reviewType }}</el-tag>
              <span>{{ review.createdAt }} · {{ review.content }}</span>
            </li>
          </ul>
        </el-card>
      </div>
    </template>
  </section>
</template>

<style scoped>
.page {
  padding: 24px;
}

.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.page-head h1 {
  margin: 0;
  font-size: 20px;
}

.page-sub {
  margin: 4px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.block {
  margin-bottom: 16px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 16px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.meta {
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.upload-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.review-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
}

.review-list li {
  display: flex;
  align-items: flex-start;
  gap: 6px;
}
</style>
