<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { fetchClassScope } from '../api/admin';
import { cleanupFile, fetchFiles, fileDownloadUrl, uploadFile } from '../api/files';
import { useAuthStore } from '../stores/auth';
import type { ClassScopeView, FileObjectView } from '../types';

const auth = useAuthStore();
const canCleanup = computed(() => auth.user?.activeRole === 'ADMIN');

const files = ref<FileObjectView[]>([]);
const scope = ref<ClassScopeView | null>(null);
const loading = ref(false);
const uploading = ref(false);
const errorMessage = ref('');

const selectedFile = ref<File | null>(null);
const purpose = ref('LESSON_MATERIAL');
const classId = ref('');

const purposeOptions = [
  { label: '课堂资料', value: 'LESSON_MATERIAL' },
  { label: '课程资料', value: 'COURSE_MATERIAL' },
  { label: '作业参考资料', value: 'ASSIGNMENT_MATERIAL' },
  { label: '学生提交', value: 'SUBMISSION' },
  { label: '教案', value: 'LESSON_PLAN' },
  { label: '其他', value: 'OTHER' },
];

function formatSize(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`;
  }
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
}

function formatTime(value: string): string {
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement;
  selectedFile.value = input.files?.[0] ?? null;
}

async function loadData(): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  try {
    const [fileList, classScope] = await Promise.all([fetchFiles(), fetchClassScope()]);
    files.value = fileList;
    scope.value = classScope;
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载文件失败';
  } finally {
    loading.value = false;
  }
}

async function handleCleanup(file: FileObjectView): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认清理文件 ${file.fileName}（${file.fileId}）？被业务引用的文件会被拒绝。`,
      '清理文件',
      { type: 'warning' },
    );
    const cleaned = await cleanupFile(file.fileId);
    ElMessage.success(`文件已标记为 ${cleaned.status}`);
    await loadData();
  } catch (error) {
    if (error !== 'cancel' && error !== 'close') {
      ElMessage.error(error instanceof Error ? error.message : '清理失败');
    }
  }
}

async function submitUpload(): Promise<void> {
  if (!selectedFile.value) {
    ElMessage.warning('请先选择文件');
    return;
  }
  uploading.value = true;
  try {
    await uploadFile(selectedFile.value, purpose.value, classId.value);
    ElMessage.success('文件上传成功');
    selectedFile.value = null;
    await loadData();
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '上传失败');
  } finally {
    uploading.value = false;
  }
}

onMounted(loadData);
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">文件管理</h1>
    <p class="page__lede">受控文件存储与引用；文件只通过引用交付，不复制内容。</p>
  </header>


  <section class="platform-files">
    <h2>文件管理</h2>
    <p class="page-tip">
      私有文件存储；下载会重新校验当前登录身份和班级范围。
      当前可访问班级：{{ scope?.allClasses ? '全部' : (scope?.classIds.join('、') || '暂无') }}
    </p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />

    <div class="upload-card">
      <input type="file" @change="onFileChange" />
      <el-select v-model="purpose" class="upload-select">
        <el-option v-for="item in purposeOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="classId" class="upload-select" placeholder="所属班级（可选）">
        <el-option label="不绑定班级" value="" />
        <el-option v-for="id in scope?.classIds ?? []" :key="id" :label="`班级 ${id}`" :value="id" />
      </el-select>
      <el-button type="primary" :loading="uploading" @click="submitUpload">上传</el-button>
    </div>

    <el-table v-loading="loading" :data="files" border class="file-table">
      <el-table-column prop="fileId" label="文件 ID" width="100" />
      <el-table-column prop="fileName" label="文件名" min-width="180" />
      <el-table-column prop="purpose" label="用途" width="150" />
      <el-table-column prop="classId" label="班级" width="100" />
      <el-table-column label="大小" width="100">
        <template #default="{ row }">{{ formatSize(row.size) }}</template>
      </el-table-column>
      <el-table-column prop="versionNo" label="版本" width="80" />
      <el-table-column label="上传时间" width="180">
        <template #default="{ row }">{{ formatTime(row.uploadedAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="170">
        <template #default="{ row }">
          <el-link type="primary" :href="fileDownloadUrl(row.fileId)" target="_blank">下载</el-link>
          <el-button v-if="canCleanup" link type="danger" @click="handleCleanup(row)">清理</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<style scoped>
.platform-files h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.page-tip {
  margin: 0 0 16px;
  color: var(--zx-soft);
}

.upload-card {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 16px;
  margin-bottom: 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
}

.upload-select {
  width: 160px;
}
</style>
