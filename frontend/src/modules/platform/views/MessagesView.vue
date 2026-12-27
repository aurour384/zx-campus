<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { completeMessage, fetchMessages, markMessageRead } from '../api/messages';
import type { MessageView } from '../types';

const router = useRouter();
const messages = ref<MessageView[]>([]);
const filter = ref('all');
const loading = ref(false);
const errorMessage = ref('');

function formatTime(value: string | null): string {
  if (!value) {
    return '-';
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
}

async function loadMessages(): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  try {
    messages.value = await fetchMessages(filter.value);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载消息失败';
  } finally {
    loading.value = false;
  }
}

async function handleRead(message: MessageView): Promise<void> {
  try {
    await markMessageRead(message.messageId);
    await loadMessages();
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败');
  }
}

async function handleComplete(message: MessageView): Promise<void> {
  try {
    await completeMessage(message.messageId);
    await loadMessages();
    ElMessage.success('已办结');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败');
  }
}

function openAction(message: MessageView): void {
  if (message.actionPath) {
    void router.push(message.actionPath);
  }
}

onMounted(loadMessages);
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">消息与待办</h1>
    <p class="page__lede">截止提醒、退回待办与改进通知；站内信为唯一入口。</p>
  </header>


  <section class="platform-messages">
    <h2>消息与待办</h2>
    <p class="page-tip">同一事件只生成一条提醒；已读不等于办结，办结状态单独记录。</p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />

    <el-tabs v-model="filter" @tab-change="loadMessages">
      <el-tab-pane label="全部" name="all" />
      <el-tab-pane label="未读" name="unread" />
      <el-tab-pane label="待办" name="todo" />
    </el-tabs>

    <el-table v-loading="loading" :data="messages" border>
      <el-table-column prop="title" label="标题" min-width="180" />
      <el-table-column prop="content" label="内容" min-width="220" />
      <el-table-column label="来源" width="180">
        <template #default="{ row }">
          {{ row.sourceType ?? '-' }} / {{ row.sourceId ?? '-' }}
        </template>
      </el-table-column>
      <el-table-column label="已读" width="100">
        <template #default="{ row }">{{ row.readAt ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column label="办结" width="100">
        <template #default="{ row }">{{ row.completedAt ? '是' : '否' }}</template>
      </el-table-column>
      <el-table-column label="时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="230">
        <template #default="{ row }">
          <el-button v-if="!row.readAt" size="small" @click="handleRead(row)">标记已读</el-button>
          <el-button v-if="!row.completedAt" size="small" type="primary" @click="handleComplete(row)">办结</el-button>
          <el-button v-if="row.actionPath" size="small" @click="openAction(row)">打开</el-button>
        </template>
      </el-table-column>
    </el-table>
  </section>
</template>

<style scoped>
.platform-messages h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.page-tip {
  color: var(--zx-soft);
  margin: 0 0 12px;
}
</style>
