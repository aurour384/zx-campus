<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ApiRequestError } from '@/api/http';
import { fetchClasses } from '@/modules/academic/api/directory';
import type { ClassView } from '@/modules/academic/types';
import { useAuthStore } from '@/modules/platform/stores/auth';
import {
  confirmLessonPrep,
  createLessonPrep,
  fetchLessonPrep,
  fetchLessonReviews,
  submitLessonPrep,
  uploadLessonMaterial,
} from '../api/teaching';
import type { LessonPrepMaterialView, LessonPrepReviewView, LessonPrepView } from '../types';
import { uploadFile as uploadPlatformFile } from '@/modules/platform/api/files';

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
const auth = useAuthStore();
/** 备课确认的写操作只对任课教师开放；管理员看只读记录（A11）。 */
const isTeacher = computed(() => auth.user?.activeRole === 'TEACHER');

const createForm = reactive({ title: '第一次备课', requiredTypes: ['LESSON_PLAN', 'SLIDE'] as string[] });
const uploadForm = reactive({ materialType: 'LESSON_PLAN', fileName: '', file: null as File | null });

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

function onFilePicked(event: Event): void {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0] ?? null;
  uploadForm.file = file;
  uploadForm.fileName = file ? file.name : '';
}

/** 先把文件真实传到平台文件库（拿 fileId），再把备课资料登记到备课包上。 */
async function uploadMaterial(): Promise<void> {
  if (!prep.value) {
    return;
  }
  if (!uploadForm.file) {
    error.value = '请先选择要上传的文件';
    return;
  }
  loading.value = true;
  error.value = '';
  notice.value = '';
  try {
    const stored = await uploadPlatformFile(uploadForm.file, 'LESSON_MATERIAL', selectedClassId.value);
    prep.value = await uploadLessonMaterial(prep.value.id, {
      materialType: uploadForm.materialType,
      fileName: uploadForm.file.name,
      fileId: stored.fileId,
    });
    notice.value = `资料已上传（附件 ${stored.fileId}），可继续上传或送审`;
    uploadForm.file = null;
    uploadForm.fileName = '';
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
  <div class="page">
    <header class="page__head">
      <h1 class="page__title">备课确认</h1>
      <p class="page__lede">
        老师上传教案/课件并送审，确认后归档；送审版、最新版、确认版分别可查，迟到建议不覆盖确认版。
      </p>
      <label class="inline-field">
        <span class="field__label">班级</span>
        <select v-model="selectedClassId" data-test="class-select" @change="loadPrep">
          <option v-for="item in classes" :key="item.classId" :value="item.classId">{{ item.name }}</option>
        </select>
      </label>
    </header>

    <div v-if="error" class="banner banner--error" role="alert">{{ error }}</div>
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>

    <section v-if="!prep" class="panel">
      <h2>新建备课包</h2>
      <p v-if="!isTeacher" class="empty">备课确认由任课教师执行；管理员可查看记录，不能新建或送审。</p>
      <form v-else class="paper-form" @submit.prevent="createPrep">
        <label class="field">
          <span class="field__label">备课标题</span>
          <input v-model="createForm.title" placeholder="如：第一次备课" data-test="create-title" />
        </label>
        <div class="field">
          <span class="field__label">必交资料</span>
          <div class="check-row">
            <label v-for="item in MATERIAL_TYPES" :key="item.value" class="check">
              <input v-model="createForm.requiredTypes" type="checkbox" :value="item.value" />
              {{ item.label }}
            </label>
          </div>
        </div>
        <button type="submit" class="btn btn--primary" :disabled="loading" data-test="create-prep">创建备课包</button>
      </form>
    </section>

    <template v-else>
      <section class="panel">
        <div class="panel__head">
          <h2>{{ prep.title }}</h2>
          <span class="tag">{{ STATUS_LABELS[prep.status] ?? prep.status }}</span>
        </div>
        <p class="meta">
          编号 {{ prep.prepNo }} · 必交：{{ prep.requiredTypes.map(labelOf).join('、') || '未设置' }}
          <span v-if="prep.submittedAt"> · 送审时间 {{ prep.submittedAt }}</span>
          <span v-if="prep.confirmedAt"> · 确认时间 {{ prep.confirmedAt }}</span>
        </p>
        <div class="actions">
          <button
            v-if="isTeacher"
            type="button"
            class="btn btn--primary"
            :disabled="loading || !canResubmit()"
            data-test="submit-prep"
            @click="submitPrep"
          >
            送审
          </button>
          <button
            v-if="isTeacher"
            type="button"
            class="btn"
            :disabled="loading || prep.status !== 'SUBMITTED'"
            data-test="confirm-prep"
            @click="confirmPrep"
          >
            确认归档
          </button>
          <span v-if="!isTeacher" class="empty">管理员只读：送审与归档由任课教师完成。</span>
        </div>
      </section>

      <section v-if="isTeacher" class="panel">
        <h2>上传资料</h2>
        <div class="upload-row">
          <label class="field">
            <span class="field__label">类型</span>
            <select v-model="uploadForm.materialType">
              <option v-for="item in MATERIAL_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
            </select>
          </label>
          <label class="field field--grow">
            <span class="field__label">选择文件</span>
            <input type="file" data-test="lesson-file" @change="onFilePicked" />
          </label>
          <label class="field field--grow">
            <span class="field__label">文件名</span>
            <input v-model="uploadForm.fileName" readonly placeholder="选择文件后自动带出" />
          </label>
          <button type="button" class="btn" :disabled="loading" data-test="upload-material" @click="uploadMaterial">上传</button>
        </div>
        <p class="meta">文件先上传到平台文件库并登记附件编号，再挂到备课包上；同一类型多版本会保留。</p>
      </section>
      <section v-else class="panel">
        <h2>上传资料</h2>
        <p class="empty">管理员只读：资料上传由任课教师完成。</p>
      </section>

      <div class="grid">
        <section class="panel">
          <h2>最新版资料</h2>
          <p v-if="latestList().length === 0" class="empty">尚未上传资料。</p>
          <table v-else class="data-table">
            <thead>
              <tr>
                <th>类型</th>
                <th>文件</th>
                <th>版本</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="material in latestList()" :key="material.id">
                <td>{{ material.typeLabel }}</td>
                <td>{{ material.fileName }}</td>
                <td class="num">v{{ material.versionNo }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <section class="panel">
          <h2>送审版 / 确认版</h2>
          <p
            v-if="Object.keys(prep.submittedSnapshot).length === 0 && Object.keys(prep.confirmedSnapshot).length === 0"
            class="empty"
          >
            尚未送审。
          </p>
          <table v-else class="data-table">
            <thead>
              <tr>
                <th>阶段</th>
                <th>类型</th>
                <th>资料</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(materialId, type) in prep.submittedSnapshot" :key="`s-${type}`">
                <td>送审</td>
                <td>{{ labelOf(type) }}</td>
                <td>{{ snapshotName(materialId) }}</td>
              </tr>
              <tr v-for="(materialId, type) in prep.confirmedSnapshot" :key="`c-${type}`">
                <td>确认</td>
                <td>{{ labelOf(type) }}</td>
                <td>{{ snapshotName(materialId) }}</td>
              </tr>
            </tbody>
          </table>
        </section>

        <section class="panel">
          <div class="panel__head">
            <h2>本轮建议</h2>
            <button type="button" class="btn btn--small" @click="loadAllReviews">查看历次建议</button>
          </div>
          <p v-if="prep.reviews.length === 0" class="empty">暂无建议。</p>
          <ul v-else class="review-list">
            <li v-for="review in prep.reviews" :key="review.id">
              <span v-if="review.late" class="tag tag--alert">迟到</span>
              <span class="tag">{{ review.reviewType }}</span>
              <span>{{ review.content }}</span>
            </li>
          </ul>
          <template v-if="allReviews.length > 0">
            <hr class="rule" />
            <ul class="review-list">
              <li v-for="review in allReviews" :key="`all-${review.id}`">
                <span v-if="review.late" class="tag tag--alert">迟到</span>
                <span class="tag">{{ review.reviewType }}</span>
                <span>{{ review.createdAt }} · {{ review.content }}</span>
              </li>
            </ul>
          </template>
        </section>
      </div>
    </template>
  </div>
</template>

<style scoped>
.panel {
  padding: 16px 20px;
  background: var(--zx-paper);
  border: 1px solid var(--zx-line);
  border-radius: 6px;
}

.panel h2 {
  margin: 0 0 12px;
  font-size: 16px;
}

.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.panel__head h2 {
  margin: 0;
}

.inline-field {
  display: flex;
  align-items: center;
  gap: 8px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));
  gap: 16px;
}

input,
select,
button {
  padding: 6px 10px;
  border: 1px solid var(--zx-line);
  border-radius: 4px;
  font: inherit;
  background: #fff;
  color: var(--zx-ink);
}

.check-row {
  display: flex;
  gap: 14px;
  flex-wrap: wrap;
}

.check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.upload-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  align-items: flex-end;
}

.field--grow {
  min-width: 200px;
  flex: 1;
}

.banner {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 14px;
  border-radius: 4px;
}

.banner--ok {
  background: #eaf7ef;
  color: #1c6b3a;
}

.banner--error {
  background: #fdecec;
  color: #a12626;
}

.meta {
  margin: 0 0 12px;
  color: var(--zx-soft);
  font-size: 13px;
}

.actions {
  display: flex;
  gap: 10px;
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

.tag--alert {
  border-color: #e3b8b3;
  color: var(--zx-annotation);
}

.rule {
  border: none;
  border-top: 1px solid var(--zx-line);
  margin: 12px 0;
}
</style>
