<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { fetchClassScope } from '../api/admin';
import { fetchVideos, uploadVideo, videoContentUrl } from '../api/videos';
import { useAuthStore } from '../stores/auth';
import type { ClassScopeView, VideoView } from '../types';

const auth = useAuthStore();
const videos = ref<VideoView[]>([]);
const scope = ref<ClassScopeView | null>(null);
const loading = ref(false);
const uploading = ref(false);
const errorMessage = ref('');
const selectedVideo = ref<VideoView | null>(null);

const selectedFile = ref<File | null>(null);
const sessionId = ref('');
const classId = ref('');

const canUpload = computed(() =>
  ['ADMIN', 'TEACHER'].some((role) => auth.user?.activeRole === role),
);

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
    const [videoList, classScope] = await Promise.all([fetchVideos(), fetchClassScope()]);
    videos.value = videoList;
    scope.value = classScope;
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载录屏失败';
  } finally {
    loading.value = false;
  }
}

async function submitUpload(): Promise<void> {
  if (!selectedFile.value || !sessionId.value.trim() || !classId.value.trim()) {
    ElMessage.warning('请选择视频文件并填写场次、班级');
    return;
  }
  uploading.value = true;
  try {
    await uploadVideo(selectedFile.value, sessionId.value.trim(), classId.value.trim());
    ElMessage.success('录屏上传成功');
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
    <h1 class="page__title">课堂录屏</h1>
    <p class="page__lede">录屏登记、转写与片段预览；AI 摘要为模拟，权限允许范围内可见。</p>
  </header>


  <section class="platform-videos">
    <h2>课堂录屏</h2>
    <p class="page-tip">
      按班级与场次授权回看；转写/评价状态与视频播放分开保存，转写失败不影响已有视频播放。
      当前可访问班级：{{ scope?.allClasses ? '全部' : (scope?.classIds.join('、') || '暂无') }}
    </p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />

    <div v-if="canUpload" class="upload-card">
      <input type="file" accept="video/*" @change="onFileChange" />
      <el-input v-model="sessionId" class="upload-input" placeholder="场次 ID，如 5001" />
      <el-select v-model="classId" class="upload-input" placeholder="所属班级">
        <el-option v-for="id in scope?.classIds ?? []" :key="id" :label="`班级 ${id}`" :value="id" />
      </el-select>
      <el-button type="primary" :loading="uploading" @click="submitUpload">上传录屏</el-button>
    </div>

    <el-table v-loading="loading" :data="videos" border class="video-table">
      <el-table-column prop="videoId" label="录屏 ID" width="90" />
      <el-table-column prop="sessionId" label="场次" width="100" />
      <el-table-column prop="classId" label="班级" width="100" />
      <el-table-column prop="status" label="视频状态" width="110" />
      <el-table-column prop="transcriptStatus" label="转写状态" width="110" />
      <el-table-column prop="evaluationStatus" label="评价状态" width="110" />
      <el-table-column label="上传时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="100">
        <template #default="{ row }">
          <el-button size="small" @click="selectedVideo = row">试播</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="selectedVideo" class="player-card">
      <div class="player-title">
        正在播放：录屏 {{ selectedVideo.videoId }}（场次 {{ selectedVideo.sessionId }}，班级
        {{ selectedVideo.classId }}）
      </div>
      <video
        :key="selectedVideo.videoId"
        class="video-player"
        :src="videoContentUrl(selectedVideo.videoId)"
        controls
        preload="metadata"
      />
    </div>
  </section>
</template>

<style scoped>
.platform-videos h2 {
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

.upload-input {
  width: 180px;
}

.player-card {
  margin-top: 20px;
  padding: 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
}

.player-title {
  margin-bottom: 12px;
  color: var(--zx-soft);
}

.video-player {
  width: min(720px, 100%);
  max-height: 480px;
  background: #000;
}
</style>
