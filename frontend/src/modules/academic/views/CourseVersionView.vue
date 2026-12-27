<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  addOutlineItem,
  compareCourseVersions,
  createCourseVersion,
  exportOutlineItems,
  fetchCourseVersions,
  fetchOutlineItems,
  fetchPublication,
  generateCourseDraft,
  importOutlineItems,
  publishCourseVersion,
  reviewCourseDraft,
  reviseCourseVersion,
} from '../api/course';
import type {
  CoursePublicationView,
  CourseDraftView,
  CourseVersionCompareView,
  CourseVersionView,
  OutlineItemView,
  OutlineLevel,
} from '../types';

const LEVELS: OutlineLevel[] = ['STAGE', 'TOPIC', 'CHAPTER', 'LESSON'];
const LEVEL_LABELS: Record<OutlineLevel, string> = {
  STAGE: '阶段',
  TOPIC: '专题',
  CHAPTER: '章节',
  LESSON: '课题',
};

const versions = ref<CourseVersionView[]>([]);
const items = ref<OutlineItemView[]>([]);
const selectedVersionId = ref('');
const publication = ref<CoursePublicationView | null>(null);
const compareTargetId = ref('');
const comparing = ref(false);
const compareResult = ref<CourseVersionCompareView | null>(null);
const draftResult = ref<CourseDraftView | null>(null);
const draftSelected = ref<string[]>([]);
const draftBusy = ref(false);

const loading = ref(false);
const submitting = ref(false);
const error = ref('');
const formError = ref('');
const notice = ref('');

const versionForm = reactive({ versionCode: '', name: '' });
const itemForm = reactive({
  level: 'STAGE' as OutlineLevel,
  parentId: '',
  name: '',
  coreTechnology: '',
  standardHours: 2,
  sortOrder: 1,
  aiReviewed: true,
});

const selectedVersion = computed(() =>
  versions.value.find(item => item.courseVersionId === selectedVersionId.value) ?? null,
);
const compareTargets = computed(() =>
  versions.value.filter(version => version.courseVersionId !== selectedVersionId.value),
);
const compareChanges = computed(() =>
  (compareResult.value?.changes ?? []).filter(entry => entry.changeType !== 'UNCHANGED'),
);
const levelIndex = computed(() => LEVELS.indexOf(itemForm.level));
const parentOptions = computed(() => {
  if (levelIndex.value === 0) return [];
  const parentLevel = LEVELS[levelIndex.value - 1];
  return items.value.filter(item => item.level === parentLevel && item.status === 'ACTIVE');
});
const isDraft = computed(() => selectedVersion.value?.status === 'DRAFT');

const filter = reactive({
  keyword: '',
  level: '' as OutlineLevel | '',
  status: '' as string,
  aiReviewed: '' as '' | 'true' | 'false',
});
const filteredItems = computed(() => {
  const kw = filter.keyword.trim().toLowerCase();
  return items.value.filter(item => {
    if (filter.level && item.level !== filter.level) return false;
    if (filter.status && item.status !== filter.status) return false;
    if (filter.aiReviewed && String(item.aiReviewed) !== filter.aiReviewed) return false;
    if (!kw) return true;
    return (
      item.name.toLowerCase().includes(kw) ||
      (item.coreTechnology?.toLowerCase().includes(kw) ?? false)
    );
  });
});

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadItems(): Promise<void> {
  publication.value = null;
  if (!selectedVersionId.value) {
    items.value = [];
    return;
  }
  items.value = await fetchOutlineItems(selectedVersionId.value);
  if (!isDraft.value) {
    publication.value = await fetchPublication(selectedVersionId.value);
  }
  itemForm.parentId = '';
}

async function loadAll(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    versions.value = await fetchCourseVersions();
    if (!selectedVersionId.value && versions.value.length > 0) {
      selectedVersionId.value = versions.value[0].courseVersionId;
    }
    if (selectedVersionId.value && !versions.value.some(v => v.courseVersionId === selectedVersionId.value)) {
      selectedVersionId.value = versions.value[0]?.courseVersionId ?? '';
    }
    await loadItems();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function submitVersion(): Promise<void> {
  if (!versionForm.versionCode.trim() || !versionForm.name.trim()) {
    formError.value = '版本编码与版本名称不能为空';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createCourseVersion({
      versionCode: versionForm.versionCode.trim(),
      name: versionForm.name.trim(),
    });
    notice.value = `课程版本已创建：${created.name}（${created.versionCode}）`;
    selectedVersionId.value = created.courseVersionId;
    versionForm.versionCode = '';
    versionForm.name = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitItem(): Promise<void> {
  if (!selectedVersionId.value) {
    formError.value = '请先选择课程版本';
    return;
  }
  if (levelIndex.value > 0 && !itemForm.parentId) {
    formError.value = `${LEVEL_LABELS[itemForm.level]}必须选择上一级目录`;
    return;
  }
  if (!itemForm.name.trim() || !Number.isInteger(itemForm.standardHours) || itemForm.standardHours < 1) {
    formError.value = '目录名称不能为空，标准课时必须为正整数';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await addOutlineItem({
      courseVersionId: selectedVersionId.value,
      parentId: levelIndex.value > 0 ? itemForm.parentId : undefined,
      level: itemForm.level,
      name: itemForm.name.trim(),
      coreTechnology: itemForm.coreTechnology.trim() || undefined,
      standardHours: itemForm.standardHours,
      sortOrder: itemForm.sortOrder,
      aiReviewed: itemForm.aiReviewed,
    });
    notice.value = `已新增${LEVEL_LABELS[created.level]}：${created.name}`;
    itemForm.name = '';
    itemForm.coreTechnology = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function publish(): Promise<void> {
  if (!selectedVersionId.value) return;
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const result = await publishCourseVersion(selectedVersionId.value);
    publication.value = result;
    notice.value = `整稿发布完成：${result.lessonCount} 个课题，累计 ${result.totalHours} 标准课时；目录已锁定`;
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function onRevise(): Promise<void> {
  if (!selectedVersion.value) return;
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await reviseCourseVersion(selectedVersion.value.courseVersionId);
    notice.value = `已生成修订稿：${created.name}（${created.versionCode}），旧班仍按原版本查看`;
    selectedVersionId.value = created.courseVersionId;
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function onCompare(): Promise<void> {
  if (!selectedVersionId.value || !compareTargetId.value) return;
  comparing.value = true;
  formError.value = '';
  try {
    compareResult.value = await compareCourseVersions(selectedVersionId.value, compareTargetId.value);
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    comparing.value = false;
  }
}

async function onGenerateDraft(): Promise<void> {
  if (!selectedVersionId.value) return;
  draftBusy.value = true;
  formError.value = '';
  try {
    draftResult.value = await generateCourseDraft(selectedVersionId.value);
    draftSelected.value = draftResult.value.outlineItems
      .filter(item => !item.aiReviewed)
      .map(item => item.itemId);
    notice.value = `已生成草案 ${draftResult.value.outlineItems.length} 条，勾选核对后入稿`;
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    draftBusy.value = false;
  }
}

async function onReviewDraft(): Promise<void> {
  if (!selectedVersionId.value || !draftResult.value) return;
  if (draftSelected.value.length === 0) {
    formError.value = '请至少勾选一条未核对条目';
    return;
  }
  draftBusy.value = true;
  formError.value = '';
  try {
    const result = await reviewCourseDraft(selectedVersionId.value, draftSelected.value);
    notice.value = result.canPublish
      ? `已核对 ${result.reviewedCount} 条，剩余未核对 ${result.unreviewedCount} 条，可整稿发布`
      : `已核对 ${result.reviewedCount} 条，剩余未核对 ${result.unreviewedCount} 条`;
    draftResult.value = null;
    draftSelected.value = [];
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    draftBusy.value = false;
  }
}

async function onImportFile(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file || !selectedVersionId.value) return;
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const parsed: unknown = JSON.parse(await file.text());
    const rows = Array.isArray(parsed)
      ? parsed
      : typeof parsed === 'object' && parsed !== null && Array.isArray((parsed as { rows?: unknown }).rows)
        ? (parsed as { rows: unknown[] }).rows
        : null;
    if (!rows) {
      formError.value = '导入文件需为目录行数组或含 rows 数组的对象';
      return;
    }
    const result = await importOutlineItems(selectedVersionId.value, { rows });
    notice.value = `导入完成：新增 ${result.created} 项，跳过同名 ${result.skipped} 项`;
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function onExport(): Promise<void> {
  if (!selectedVersionId.value) return;
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const rows = await exportOutlineItems(selectedVersionId.value, {
      keyword: filter.keyword,
      level: filter.level,
      status: filter.status,
      aiReviewed: filter.aiReviewed === '' ? undefined : filter.aiReviewed === 'true',
    });
    if (typeof URL.createObjectURL === 'function') {
      const blob = new Blob([JSON.stringify(rows, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = `${selectedVersion.value?.versionCode ?? 'course'}-outline.json`;
      link.click();
      URL.revokeObjectURL(url);
    }
    notice.value = `已导出当前筛选范围的 ${rows.length} 项目录`;
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

function onLevelChange(): void {
  itemForm.parentId = '';
}

onMounted(loadAll);
</script>

<template>
  <div class="course">
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>
    <div v-if="formError" class="banner banner--error" role="alert">{{ formError }}</div>
    <div v-if="error" class="banner banner--error" role="alert">
      {{ error }}
      <button type="button" @click="loadAll">重试</button>
    </div>

    <section class="panel">
      <div class="panel__head">
        <h2>课程体系与版本（甲03）</h2>
        <label class="inline-field">
          选择版本
          <select v-model="selectedVersionId" data-test="version-select" @change="loadItems">
            <option value="">请选择</option>
            <option v-for="version in versions" :key="version.courseVersionId" :value="version.courseVersionId">
              {{ version.versionCode }} · {{ version.name }}（{{ version.status }}）
            </option>
          </select>
        </label>
      </div>
      <form class="form" @submit.prevent="submitVersion">
        <input v-model="versionForm.versionCode" placeholder="版本编码" data-test="version-code" />
        <input v-model="versionForm.name" placeholder="版本名称" data-test="version-name" />
        <button type="submit" :disabled="submitting" data-test="submit-version">新建课程版本</button>
      </form>
      <p v-if="selectedVersion && isDraft" class="muted">
        当前版本为草稿，可维护四级目录；整稿发布后目录锁定，旧班仍按原版本查看。
      </p>
      <p v-else-if="selectedVersion" class="muted">当前版本已发布，目录只读；如需调整请新建课程版本。</p>
      <button
        v-if="isDraft"
        type="button"
        :disabled="submitting"
        data-test="publish-version"
        @click="publish"
      >
        整稿发布（排除停用及未核对 AI 课题）
      </button>
      <div v-if="publication" class="summary" data-test="publication-summary">
        阶段 {{ publication.stageCount }} ｜ 专题 {{ publication.topicCount }} ｜ 章节 {{ publication.chapterCount }}
        ｜ 课题 {{ publication.lessonCount }} ｜ 累计标准课时 {{ publication.totalHours }}
      </div>
      <div class="tools">
        <button
          v-if="selectedVersion && selectedVersion.status === 'PUBLISHED'"
          type="button"
          :disabled="submitting"
          data-test="revise-version"
          @click="onRevise"
        >
          生成修订稿（换版）
        </button>
        <button
          v-if="isDraft"
          type="button"
          :disabled="draftBusy"
          data-test="generate-draft"
          @click="onGenerateDraft"
        >
          AI 生成草案
        </button>
        <label v-if="selectedVersionId" class="inline-field">
          对比版本
          <select v-model="compareTargetId" data-test="compare-target">
            <option value="">请选择</option>
            <option v-for="version in compareTargets" :key="version.courseVersionId" :value="version.courseVersionId">
              {{ version.versionCode }} · {{ version.name }}
            </option>
          </select>
        </label>
        <button
          v-if="selectedVersionId"
          type="button"
          :disabled="comparing || !compareTargetId"
          data-test="compare-versions"
          @click="onCompare"
        >
          版本对比
        </button>
      </div>
      <div v-if="compareResult" class="summary" data-test="compare-summary">
        {{ compareResult.base.versionCode }} → {{ compareResult.target.versionCode }}：
        新增 {{ compareResult.counts.added }} ｜ 移除 {{ compareResult.counts.removed }} ｜ 修改
        {{ compareResult.counts.modified }} ｜ 移动 {{ compareResult.counts.moved }} ｜ 课时差
        {{ compareResult.hoursDelta > 0 ? `+${compareResult.hoursDelta}` : compareResult.hoursDelta }}
      </div>
      <table v-if="compareChanges.length" class="data-table" data-test="compare-changes">
        <thead>
          <tr>
            <th>差异</th>
            <th>层级</th>
            <th>名称</th>
            <th>字段变化</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="entry in compareChanges" :key="`${entry.changeType}:${entry.path}`">
            <td>{{ entry.changeType }}</td>
            <td>{{ LEVEL_LABELS[entry.level] }}</td>
            <td>{{ entry.name }}</td>
            <td>
              {{ entry.changedFields.map(field => `${field.field}: ${field.baseValue ?? '-'} → ${field.targetValue ?? '-'}`).join('；') || '-' }}
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="draftResult" class="summary" data-test="draft-result">
        <strong>AI 草案 {{ draftResult.outlineItems.length }} 条（未入稿，勾选核对后入稿）：</strong>
        <ul class="plain-list">
          <li v-for="item in draftResult.outlineItems" :key="item.itemId">
            <label class="inline-field">
              <input
                v-model="draftSelected"
                type="checkbox"
                :value="item.itemId"
                :disabled="item.aiReviewed || draftBusy"
              />
              {{ LEVEL_LABELS[item.level] }}：{{ item.name }}
              <span v-if="item.aiReviewed" class="muted">（已核对）</span>
            </label>
          </li>
        </ul>
        <button type="button" :disabled="draftBusy" data-test="review-draft" @click="onReviewDraft">
          人工核对后入稿（{{ draftSelected.length }} 条）
        </button>
      </div>
    </section>

    <div class="grid">
      <section class="panel">
        <h2>四级目录维护</h2>
        <form class="form" @submit.prevent="submitItem">
          <select v-model="itemForm.level" data-test="outline-level" @change="onLevelChange">
            <option v-for="level in LEVELS" :key="level" :value="level">{{ LEVEL_LABELS[level] }}</option>
          </select>
          <select v-if="levelIndex > 0" v-model="itemForm.parentId" data-test="outline-parent">
            <option value="">选择上一级{{ LEVEL_LABELS[LEVELS[levelIndex - 1]] }}</option>
            <option v-for="parent in parentOptions" :key="parent.itemId" :value="parent.itemId">
              {{ parent.name }}
            </option>
          </select>
          <input v-model="itemForm.name" placeholder="名称" data-test="outline-name" />
          <input v-model="itemForm.coreTechnology" placeholder="核心技术（可选）" />
          <input v-model.number="itemForm.standardHours" type="number" min="1" placeholder="标准课时" data-test="outline-hours" />
          <input v-model.number="itemForm.sortOrder" type="number" placeholder="排序" />
          <label class="inline-field">
            <input v-model="itemForm.aiReviewed" type="checkbox" data-test="outline-ai-reviewed" />
            AI 建议已人工核对
          </label>
          <button type="submit" :disabled="submitting || !isDraft" data-test="submit-outline">
            新增目录项
          </button>
        </form>
      </section>

      <section class="panel">
        <div class="panel__head">
          <h2>目录清单</h2>
          <div class="tools">
            <label v-if="isDraft" class="inline-field">
              导入课题 JSON
              <input type="file" accept=".json,application/json" data-test="import-file" @change="onImportFile" />
            </label>
            <button type="button" :disabled="submitting || !selectedVersionId" data-test="export-outline" @click="onExport">
              按筛选导出
            </button>
          </div>
        </div>
        <div class="filters">
          <input v-model="filter.keyword" placeholder="按名称或核心技术筛选" data-test="filter-keyword" />
          <select v-model="filter.level" data-test="filter-level">
            <option value="">全部层级</option>
            <option v-for="level in LEVELS" :key="level" :value="level">{{ LEVEL_LABELS[level] }}</option>
          </select>
          <select v-model="filter.status" data-test="filter-status">
            <option value="">全部状态</option>
            <option value="ACTIVE">ACTIVE</option>
            <option value="DISABLED">DISABLED</option>
          </select>
          <select v-model="filter.aiReviewed" data-test="filter-ai">
            <option value="">AI 核对不限</option>
            <option value="true">已核对</option>
            <option value="false">未核对</option>
          </select>
        </div>
        <p v-if="loading" class="muted">加载中…</p>
        <p v-else-if="filteredItems.length === 0" class="muted">当前筛选范围暂无目录项。</p>
        <table v-else class="data-table">
          <thead>
            <tr>
              <th>层级</th>
              <th>名称</th>
              <th>标准课时</th>
              <th>状态</th>
              <th>AI 核对</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in filteredItems" :key="item.itemId">
              <td>{{ LEVEL_LABELS[item.level] }}</td>
              <td :style="{ paddingLeft: `${8 + LEVELS.indexOf(item.level) * 16}px` }">{{ item.name }}</td>
              <td>{{ item.standardHours }}</td>
              <td>{{ item.status }}</td>
              <td>{{ item.aiReviewed ? '已核对' : '未核对' }}</td>
            </tr>
          </tbody>
        </table>
      </section>
    </div>
  </div>
</template>

<style scoped>
.course {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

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

.form {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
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

button {
  cursor: pointer;
  border-color: var(--zx-brand);
  color: var(--zx-brand);
}

button:disabled {
  opacity: 0.6;
  cursor: not-allowed;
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

.muted {
  color: var(--zx-soft);
  font-size: 13px;
}

.summary {
  margin-top: 10px;
  padding: 8px 12px;
  background: #f2f7fb;
  border-radius: 4px;
}

.data-table {
  width: 100%;
  border-collapse: collapse;
}

.tools,
.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}

.filters {
  margin-bottom: 12px;
}

.data-table th,
.data-table td {
  padding: 8px 10px;
  border-bottom: 1px solid var(--zx-line);
  text-align: left;
}

.plain-list {
  margin: 8px 0;
  padding-left: 20px;
}
</style>
