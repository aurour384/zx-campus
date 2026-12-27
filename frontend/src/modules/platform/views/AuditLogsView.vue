<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { fetchAuditLogs } from '../api/audit';
import type { AuditLogView } from '../types';

const logs = ref<AuditLogView[]>([]);
const action = ref('');
const result = ref('');
const limit = ref(100);
const loading = ref(false);
const errorMessage = ref('');

function formatTime(value: string | null): string {
  if (!value) {
    return '-';
  }
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { hour12: false });
}

async function loadLogs(): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  try {
    logs.value = await fetchAuditLogs({
      action: action.value || undefined,
      result: result.value || undefined,
      limit: limit.value,
    });
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载审计日志失败';
  } finally {
    loading.value = false;
  }
}

onMounted(loadLogs);
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">审计日志</h1>
    <p class="page__lede">登录、授权与关键操作留痕；只读，不可修改。</p>
  </header>


  <section class="platform-audit">
    <h2>操作日志</h2>
    <p class="page-tip">登录、退出、角色切换、文件与配置操作审计；不记录密码、令牌或文件内容。</p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />

    <div class="filters">
      <el-input v-model="action" placeholder="动作，如 LOGIN_SUCCESS" clearable />
      <el-select v-model="result" placeholder="结果" clearable>
        <el-option label="成功" value="SUCCESS" />
        <el-option label="失败" value="FAILED" />
        <el-option label="拒绝" value="DENIED" />
      </el-select>
      <el-input-number v-model="limit" :min="1" :max="200" />
      <el-button type="primary" @click="loadLogs">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="logs" border>
      <el-table-column prop="auditId" label="ID" width="80" />
      <el-table-column label="时间" width="180">
        <template #default="{ row }">{{ formatTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作人" min-width="150">
        <template #default="{ row }">
          {{ row.actorUsername ?? '-' }}{{ row.actorAccountId ? ` (#${row.actorAccountId})` : '' }}
        </template>
      </el-table-column>
      <el-table-column prop="action" label="动作" width="190" />
      <el-table-column label="对象" min-width="150">
        <template #default="{ row }">{{ row.targetType ?? '-' }} / {{ row.targetId ?? '-' }}</template>
      </el-table-column>
      <el-table-column prop="result" label="结果" width="90" />
      <el-table-column prop="detail" label="摘要" min-width="260" />
      <el-table-column prop="traceId" label="Trace" min-width="150" />
    </el-table>
  </section>
</template>

<style scoped>
.platform-audit h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.page-tip {
  color: var(--zx-soft);
  margin: 0 0 12px;
}

.filters {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.filters .el-input,
.filters .el-select {
  width: 200px;
}
</style>
