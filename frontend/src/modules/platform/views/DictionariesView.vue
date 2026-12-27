<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import {
  createDictionaryItem,
  createDictionaryType,
  fetchDictionaryItems,
  fetchDictionaryTypes,
  fetchParameterHistory,
  fetchParameters,
  restoreParameter,
  updateDictionaryItem,
  updateDictionaryType,
  updateParameter,
} from '../api/settings';
import type {
  DictionaryItemView,
  DictionaryTypeView,
  ParameterHistoryView,
  ParameterView,
} from '../types';

const types = ref<DictionaryTypeView[]>([]);
const items = ref<DictionaryItemView[]>([]);
const parameters = ref<ParameterView[]>([]);
const history = ref<ParameterHistoryView[]>([]);
const selectedTypeId = ref('');
const selectedParameterKey = ref('');
const loading = ref(false);
const errorMessage = ref('');

const typeForm = ref({ code: '', name: '' });
const itemForm = ref({ code: '', label: '', storageValue: '' });

async function loadTypes(): Promise<void> {
  types.value = await fetchDictionaryTypes();
  if (!selectedTypeId.value && types.value.length > 0) {
    await selectType(types.value[0].typeId);
  }
}

async function loadParameters(): Promise<void> {
  parameters.value = await fetchParameters();
}

async function loadAll(): Promise<void> {
  loading.value = true;
  errorMessage.value = '';
  try {
    await Promise.all([loadTypes(), loadParameters()]);
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载字典与参数失败';
  } finally {
    loading.value = false;
  }
}

async function selectType(typeId: string): Promise<void> {
  selectedTypeId.value = typeId;
  itemForm.value = { code: '', label: '', storageValue: '' };
  try {
    items.value = await fetchDictionaryItems(typeId);
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载选项失败');
  }
}

async function submitType(): Promise<void> {
  if (!typeForm.value.code.trim() || !typeForm.value.name.trim()) {
    ElMessage.warning('类型编码与名称不能为空');
    return;
  }
  try {
    const created = await createDictionaryType({
      code: typeForm.value.code.trim(),
      name: typeForm.value.name.trim(),
    });
    typeForm.value = { code: '', name: '' };
    await loadTypes();
    await selectType(created.typeId);
    ElMessage.success('字典类型已创建');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建失败');
  }
}

async function toggleType(type: DictionaryTypeView): Promise<void> {
  try {
    await updateDictionaryType(type.typeId, {
      name: type.name,
      status: type.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE',
      sortOrder: type.sortOrder,
    });
    await loadTypes();
    await selectType(type.typeId);
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '更新失败');
  }
}

async function submitItem(): Promise<void> {
  if (!selectedTypeId.value) {
    ElMessage.warning('请先选择字典类型');
    return;
  }
  if (!itemForm.value.code.trim() || !itemForm.value.label.trim() || !itemForm.value.storageValue.trim()) {
    ElMessage.warning('选项编码、名称、存储值均不能为空');
    return;
  }
  try {
    await createDictionaryItem(selectedTypeId.value, {
      code: itemForm.value.code.trim(),
      label: itemForm.value.label.trim(),
      storageValue: itemForm.value.storageValue.trim(),
    });
    itemForm.value = { code: '', label: '', storageValue: '' };
    items.value = await fetchDictionaryItems(selectedTypeId.value);
    ElMessage.success('字典选项已创建');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建失败');
  }
}

async function toggleItem(item: DictionaryItemView): Promise<void> {
  try {
    await updateDictionaryItem(item.itemId, {
      label: item.label,
      status: item.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE',
      sortOrder: item.sortOrder,
    });
    items.value = await fetchDictionaryItems(selectedTypeId.value);
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '更新失败');
  }
}

async function saveParameter(parameter: ParameterView): Promise<void> {
  try {
    await updateParameter(parameter.key, {
      value: parameter.value,
      expectedVersion: parameter.version,
    });
    await loadParameters();
    ElMessage.success('参数已保存');
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败');
  }
}

async function showHistory(parameter: ParameterView): Promise<void> {
  selectedParameterKey.value = parameter.key;
  try {
    history.value = await fetchParameterHistory(parameter.key);
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载历史失败');
  }
}

async function restore(parameter: ParameterView, version: number): Promise<void> {
  try {
    await restoreParameter(parameter.key, {
      historyVersion: version,
      expectedVersion: parameter.version,
    });
    await loadParameters();
    history.value = await fetchParameterHistory(parameter.key);
    ElMessage.success(`已恢复 v${version} 并生成新版本`);
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '恢复失败');
  }
}

onMounted(loadAll);
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">字典与参数</h1>
    <p class="page__lede">平台基础数据与参数维护；停用项不可再被选择。</p>
  </header>


  <section class="platform-settings">
    <h2>字典与参数</h2>
    <p class="page-tip">字典类型编码、选项编码与存储值创建后不可改写；停用项仍可见但不用于新建。</p>
    <el-alert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon />

    <div class="settings-grid">
      <section class="panel">
        <h3>字典类型</h3>
        <div class="inline-form">
          <el-input v-model="typeForm.code" placeholder="类型编码，如 MATERIAL_TYPE" />
          <el-input v-model="typeForm.name" placeholder="类型名称" />
          <el-button type="primary" @click="submitType">新增类型</el-button>
        </div>
        <el-table v-loading="loading" :data="types" border size="small">
          <el-table-column prop="code" label="编码" min-width="150" />
          <el-table-column prop="name" label="名称" min-width="120" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column label="操作" width="220">
            <template #default="{ row }">
              <el-button size="small" :type="row.typeId === selectedTypeId ? 'primary' : 'default'" @click="selectType(row.typeId)">选择</el-button>
              <el-button size="small" @click="toggleType(row)">{{ row.status === 'ACTIVE' ? '停用' : '恢复' }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>

      <section class="panel">
        <h3>字典选项</h3>
        <p class="sub-tip">当前类型：{{ selectedTypeId || '未选择' }}</p>
        <div class="inline-form">
          <el-input v-model="itemForm.code" placeholder="选项编码" :disabled="!selectedTypeId" />
          <el-input v-model="itemForm.label" placeholder="显示名称" :disabled="!selectedTypeId" />
          <el-input v-model="itemForm.storageValue" placeholder="存储值" :disabled="!selectedTypeId" />
          <el-button type="primary" :disabled="!selectedTypeId" @click="submitItem">新增选项</el-button>
        </div>
        <el-table :data="items" border size="small">
          <el-table-column prop="code" label="编码" width="120" />
          <el-table-column prop="label" label="显示名称" min-width="120" />
          <el-table-column prop="storageValue" label="存储值" min-width="120" />
          <el-table-column prop="status" label="状态" width="100" />
          <el-table-column label="操作" width="90">
            <template #default="{ row }">
              <el-button size="small" @click="toggleItem(row)">{{ row.status === 'ACTIVE' ? '停用' : '恢复' }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </div>

    <section class="panel parameter-panel">
      <h3>系统参数</h3>
      <el-table :data="parameters" border size="small">
        <el-table-column prop="key" label="参数键" min-width="180" />
        <el-table-column prop="description" label="说明" min-width="160" />
        <el-table-column prop="version" label="版本" width="80" />
        <el-table-column label="值" min-width="180">
          <template #default="{ row }">
            <el-input v-model="row.value" size="small" />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="230">
          <template #default="{ row }">
            <el-button size="small" type="primary" @click="saveParameter(row)">保存</el-button>
            <el-button size="small" @click="showHistory(row)">历史</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="selectedParameterKey" class="history-block">
        <h4>历史：{{ selectedParameterKey }}</h4>
        <el-table :data="history" border size="small">
          <el-table-column prop="version" label="版本" width="80" />
          <el-table-column prop="value" label="值" min-width="160" />
          <el-table-column prop="changeNote" label="说明" min-width="180" />
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <el-button
                size="small"
                @click="restore(parameters.find((p) => p.key === selectedParameterKey)!, row.version)"
              >恢复该版</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </section>
  </section>
</template>

<style scoped>
.platform-settings h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.page-tip,
.sub-tip {
  color: var(--zx-soft);
  margin: 0 0 16px;
}

.settings-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(460px, 1fr));
  gap: 16px;
}

.panel {
  padding: 16px;
  margin-bottom: 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
}

.panel h3 {
  margin: 0 0 12px;
  font-size: 16px;
}

.inline-form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
}

.inline-form .el-input {
  width: 180px;
}

.history-block {
  margin-top: 16px;
}
</style>
