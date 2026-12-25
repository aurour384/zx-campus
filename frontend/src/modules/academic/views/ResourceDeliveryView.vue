<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  addResourceVersion,
  createResource,
  deliverResource,
  fetchDeliveries,
  fetchResourceVersions,
  fetchResources,
} from '../api/resource';
import type { ProjectResourceView, ResourceDeliveryView, ResourceVersionView } from '../types';

const resources = ref<ProjectResourceView[]>([]);
const versions = ref<ResourceVersionView[]>([]);
const deliveries = ref<ResourceDeliveryView[]>([]);
const selectedResourceId = ref('');
const loading = ref(false);
const submitting = ref(false);
const error = ref('');
const formError = ref('');
const notice = ref('');

const resourceForm = reactive({ resourceCode: '', name: '', repoUrl: '' });
const versionForm = reactive({ checklist: '', fileRefIds: '' });
const deliveryForm = reactive({
  resourceVersionId: '',
  classId: '',
  teacherId: '',
  courseVersionId: '',
  outlineItemId: '',
});

const selectedResource = computed(() =>
  resources.value.find(item => item.resourceId === selectedResourceId.value) ?? null,
);

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadVersions(): Promise<void> {
  versions.value = selectedResourceId.value ? await fetchResourceVersions(selectedResourceId.value) : [];
  if (!versions.value.some(v => v.resourceVersionId === deliveryForm.resourceVersionId)) {
    deliveryForm.resourceVersionId = versions.value[0]?.resourceVersionId ?? '';
  }
}

async function loadAll(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    resources.value = await fetchResources();
    if (!selectedResourceId.value && resources.value.length > 0) {
      selectedResourceId.value = resources.value[0].resourceId;
    }
    if (selectedResourceId.value && !resources.value.some(r => r.resourceId === selectedResourceId.value)) {
      selectedResourceId.value = resources.value[0]?.resourceId ?? '';
    }
    await loadVersions();
    deliveries.value = await fetchDeliveries();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function submitResource(): Promise<void> {
  if (!resourceForm.resourceCode.trim() || !resourceForm.name.trim()) {
    formError.value = '项目库编码与名称不能为空';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createResource({
      resourceCode: resourceForm.resourceCode.trim(),
      name: resourceForm.name.trim(),
      repoUrl: resourceForm.repoUrl.trim() || undefined,
    });
    notice.value = `项目库已创建：${created.name}`;
    selectedResourceId.value = created.resourceId;
    resourceForm.resourceCode = '';
    resourceForm.name = '';
    resourceForm.repoUrl = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitVersion(): Promise<void> {
  if (!selectedResourceId.value || !versionForm.checklist.trim()) {
    formError.value = '请先选择项目并填写资料清单';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await addResourceVersion(selectedResourceId.value, {
      checklist: versionForm.checklist.trim(),
      fileRefIds: versionForm.fileRefIds.trim() || undefined,
    });
    notice.value = `已新增资料版本 v${created.versionNo}`;
    versionForm.checklist = '';
    versionForm.fileRefIds = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitDelivery(): Promise<void> {
  if (!deliveryForm.resourceVersionId || !deliveryForm.classId.trim() || !deliveryForm.teacherId.trim()) {
    formError.value = '请选择资料版本并填写班级编号与老师编号';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await deliverResource({
      resourceVersionId: deliveryForm.resourceVersionId,
      classId: deliveryForm.classId.trim(),
      teacherId: deliveryForm.teacherId.trim(),
      courseVersionId: deliveryForm.courseVersionId.trim() || undefined,
      outlineItemId: deliveryForm.outlineItemId.trim() || undefined,
    });
    notice.value = `已下发给老师 ${created.teacherId}（${created.resourceName} v${created.versionNo}），学生端不产生作业`;
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

onMounted(loadAll);
</script>

<template>
  <div class="resources">
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>
    <div v-if="formError" class="banner banner--error" role="alert">{{ formError }}</div>
    <div v-if="error" class="banner banner--error" role="alert">
      {{ error }}
      <button type="button" @click="loadAll">重试</button>
    </div>

    <div class="grid">
      <section class="panel">
        <h2>项目库（甲05）</h2>
        <select v-model="selectedResourceId" data-test="resource-select" @change="loadVersions">
          <option value="">请选择项目</option>
          <option v-for="item in resources" :key="item.resourceId" :value="item.resourceId">
            {{ item.resourceCode }} · {{ item.name }}
          </option>
        </select>
        <form class="form" @submit.prevent="submitResource">
          <input v-model="resourceForm.resourceCode" placeholder="项目库编码" data-test="resource-code" />
          <input v-model="resourceForm.name" placeholder="项目名称" data-test="resource-name" />
          <input v-model="resourceForm.repoUrl" placeholder="参考仓库地址（可选）" />
          <button type="submit" :disabled="submitting" data-test="submit-resource">新增项目</button>
        </form>
        <p v-if="selectedResource?.repoUrl" class="muted">参考仓库：{{ selectedResource.repoUrl }}</p>
      </section>

      <section class="panel">
        <h2>资料版本</h2>
        <form class="form" @submit.prevent="submitVersion">
          <input v-model="versionForm.checklist" placeholder="资料清单及版本说明" data-test="version-checklist" />
          <input v-model="versionForm.fileRefIds" placeholder="丁05 文件引用编号，逗号分隔（可选）" />
          <button type="submit" :disabled="submitting || !selectedResourceId" data-test="submit-version">
            新增资料版本
          </button>
        </form>
        <p v-if="loading" class="muted">加载中…</p>
        <p v-else-if="versions.length === 0" class="muted">该项目暂无资料版本。</p>
        <table v-else class="data-table">
          <thead><tr><th>版本</th><th>资料清单</th><th>文件引用</th></tr></thead>
          <tbody>
            <tr v-for="version in versions" :key="version.resourceVersionId">
              <td>v{{ version.versionNo }}</td>
              <td>{{ version.checklist }}</td>
              <td>{{ version.fileRefIds ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
      </section>
    </div>

    <section class="panel">
      <h2>按课程、班级与分工下发</h2>
      <form class="form" @submit.prevent="submitDelivery">
        <select v-model="deliveryForm.resourceVersionId" data-test="delivery-version">
          <option value="">选择资料版本</option>
          <option v-for="version in versions" :key="version.resourceVersionId" :value="version.resourceVersionId">
            {{ selectedResource?.name }} · v{{ version.versionNo }}
          </option>
        </select>
        <input v-model="deliveryForm.classId" placeholder="班级编号" data-test="delivery-class" />
        <input v-model="deliveryForm.teacherId" placeholder="老师编号" data-test="delivery-teacher" />
        <input v-model="deliveryForm.courseVersionId" placeholder="课程版本编号（可选）" />
        <input v-model="deliveryForm.outlineItemId" placeholder="课题编号（可选）" />
        <button type="submit" :disabled="submitting" data-test="submit-delivery">下发资料给老师</button>
      </form>
      <p class="muted">班级或老师超出分工时阻止下发；只写下发记录，不产生学生作业；旧批次回看下发当时快照。</p>
    </section>

    <section class="panel">
      <h2>下发记录与旧引用</h2>
      <p v-if="deliveries.length === 0" class="muted">暂无下发记录。</p>
      <table v-else class="data-table">
        <thead>
          <tr><th>记录</th><th>资料与版本快照</th><th>班级 / 老师</th><th>资料清单快照</th><th>文件引用快照</th></tr>
        </thead>
        <tbody>
          <tr v-for="item in deliveries" :key="item.deliveryId">
            <td>{{ item.deliveryId }}</td>
            <td>{{ item.resourceName }} · v{{ item.versionNo }}</td>
            <td>{{ item.classId }} / {{ item.teacherId }}</td>
            <td>{{ item.checklist }}</td>
            <td>{{ item.fileRefIds ?? '—' }}</td>
          </tr>
        </tbody>
      </table>
    </section>
  </div>
</template>

<style scoped>
.resources { display: flex; flex-direction: column; gap: 16px; }
.grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(320px, 1fr)); gap: 16px; }
.panel { padding: 16px 20px; background: var(--zx-paper); border: 1px solid var(--zx-line); border-radius: 6px; }
.panel h2 { margin: 0 0 12px; font-size: 16px; }
.form { display: flex; flex-direction: column; gap: 8px; margin: 12px 0; }
input, select, button { padding: 6px 10px; border: 1px solid var(--zx-line); border-radius: 4px; font: inherit; background: #fff; color: var(--zx-ink); }
button { cursor: pointer; border-color: var(--zx-brand); color: var(--zx-brand); }
button:disabled { opacity: 0.6; cursor: not-allowed; }
.banner { display: flex; gap: 12px; padding: 10px 14px; border-radius: 4px; }
.banner--ok { background: #eaf7ef; color: #1c6b3a; }
.banner--error { background: #fdecec; color: #a12626; }
.muted { color: var(--zx-soft); font-size: 13px; }
.data-table { width: 100%; border-collapse: collapse; }
.data-table th, .data-table td { padding: 8px 10px; border-bottom: 1px solid var(--zx-line); text-align: left; }
</style>
