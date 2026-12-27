<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useAuthStore } from '@/modules/platform/stores/auth';
import {
  createJobPosition,
  fetchJobMaterialCatalog,
  fetchJobPositions,
  fetchMyJobMatches,
  fetchMyJobMaterials,
  matchJob,
  removeJobMaterial,
  selectJobMaterial,
  updateJobPosition,
} from '../api/teaching';
import type { JobMatchView, JobMaterialCandidateView, JobMaterialView, JobPositionView } from '../types';

const auth = useAuthStore();
const isAdmin = computed(() => auth.user?.activeRole === 'ADMIN');

const error = ref('');
const notice = ref('');
const loading = ref(false);
const positions = ref<JobPositionView[]>([]);
const catalog = ref<JobMaterialCandidateView[]>([]);
const materials = ref<JobMaterialView[]>([]);
const matchForm = reactive({ positionId: '', jobRequirement: '' });
const result = ref<JobMatchView | null>(null);
const history = ref<JobMatchView[]>([]);
const positionForm = reactive({ title: '', source: '', duties: '', skillRequirements: '' });
const editingId = ref('');

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadPositions(): Promise<void> {
  positions.value = await fetchJobPositions();
}

async function loadStudentData(): Promise<void> {
  error.value = '';
  try {
    const [positionList, catalogList, materialList, historyList] = await Promise.all([
      fetchJobPositions(),
      fetchJobMaterialCatalog(),
      fetchMyJobMaterials(),
      fetchMyJobMatches(),
    ]);
    positions.value = positionList;
    catalog.value = catalogList;
    materials.value = materialList;
    history.value = historyList;
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function selectMaterial(candidate: JobMaterialCandidateView): Promise<void> {
  error.value = '';
  notice.value = '';
  try {
    await selectJobMaterial(candidate.materialType, candidate.refId);
    notice.value = `已选入：${candidate.label}`;
    materials.value = await fetchMyJobMaterials();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function removeMaterial(material: JobMaterialView): Promise<void> {
  error.value = '';
  notice.value = '';
  try {
    await removeJobMaterial(material.materialId);
    notice.value = `已移除：${material.label}`;
    materials.value = await fetchMyJobMaterials();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function submitMatch(): Promise<void> {
  error.value = '';
  notice.value = '';
  if (materials.value.length === 0) {
    error.value = '请先选入至少一项本人材料';
    return;
  }
  if (!matchForm.positionId && !matchForm.jobRequirement.trim()) {
    error.value = '请选择平台岗位或填写岗位要求';
    return;
  }
  loading.value = true;
  try {
    result.value = await matchJob({
      positionId: matchForm.positionId || undefined,
      jobRequirement: matchForm.jobRequirement.trim() || undefined,
      materialIds: materials.value.map((item) => item.materialId),
    });
    notice.value = '匹配结果只返回本人；请在下方核对依据与欠缺证据';
    history.value = await fetchMyJobMatches();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

function editPosition(position: JobPositionView): void {
  editingId.value = position.positionId;
  positionForm.title = position.title;
  positionForm.source = position.source;
  positionForm.duties = position.duties;
  positionForm.skillRequirements = position.skillRequirements;
}

function resetPositionForm(): void {
  editingId.value = '';
  positionForm.title = '';
  positionForm.source = '';
  positionForm.duties = '';
  positionForm.skillRequirements = '';
}

async function savePosition(): Promise<void> {
  error.value = '';
  notice.value = '';
  if (!positionForm.title.trim() || !positionForm.source.trim()
    || !positionForm.duties.trim() || !positionForm.skillRequirements.trim()) {
    error.value = '岗位名称、来源、职责和技能要求都不能为空';
    return;
  }
  try {
    if (editingId.value) {
      await updateJobPosition(editingId.value, {
        title: positionForm.title.trim(),
        source: positionForm.source.trim(),
        duties: positionForm.duties.trim(),
        skillRequirements: positionForm.skillRequirements.trim(),
      });
      notice.value = '岗位已更新';
    } else {
      await createJobPosition({
        title: positionForm.title.trim(),
        source: positionForm.source.trim(),
        duties: positionForm.duties.trim(),
        skillRequirements: positionForm.skillRequirements.trim(),
      });
      notice.value = '岗位已创建，学生可选择该岗位发起匹配';
    }
    resetPositionForm();
    await loadPositions();
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function toggleStatus(position: JobPositionView): Promise<void> {
  error.value = '';
  notice.value = '';
  try {
    const updated = await updateJobPosition(position.positionId, {
      title: position.title,
      source: position.source,
      duties: position.duties,
      skillRequirements: position.skillRequirements,
      status: position.status === 'ENABLED' ? 'DISABLED' : 'ENABLED',
    });
    notice.value = `岗位「${updated.title}」已${updated.status === 'ENABLED' ? '恢复可匹配' : '撤下'}`;
    await loadPositions();
  } catch (err) {
    error.value = messageOf(err);
  }
}

onMounted(async () => {
  if (isAdmin.value) {
    try {
      await loadPositions();
    } catch (err) {
      error.value = messageOf(err);
    }
    return;
  }
  await loadStudentData();
});
</script>

<template>
  <div class="page">
    <header class="page__head">
      <h1 class="page__title">求职材料与岗位</h1>
      <p class="page__lede">
        岗位由平台维护，不依赖企业入驻；材料只从本人已学课程与本人作品中选择，可随时移除。
        结果只返回本人，并列出匹配依据与欠缺的证据。
      </p>
    </header>

    <div v-if="error" class="banner banner--error" role="alert">{{ error }}</div>
    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>

    <template v-if="isAdmin">
      <section class="panel">
        <h2>{{ editingId ? '修改岗位' : '维护招聘岗位' }}</h2>
        <form class="paper-form" @submit.prevent="savePosition">
          <div class="field-row">
            <label class="field">
              <span class="field__label">岗位名称</span>
              <input v-model="positionForm.title" placeholder="如 Java 后端开发实习生" />
            </label>
            <label class="field">
              <span class="field__label">岗位来源</span>
              <input v-model="positionForm.source" placeholder="如 校园招聘平台" />
            </label>
          </div>
          <label class="field">
            <span class="field__label">岗位职责</span>
            <textarea v-model="positionForm.duties" rows="2"></textarea>
          </label>
          <label class="field">
            <span class="field__label">技能要求</span>
            <textarea v-model="positionForm.skillRequirements" rows="2"></textarea>
          </label>
          <div class="actions">
            <button type="submit" class="btn btn--primary" data-test="create-position">
              {{ editingId ? '保存修改' : '新建岗位' }}
            </button>
            <button v-if="editingId" type="button" class="btn" @click="resetPositionForm">取消</button>
          </div>
        </form>
      </section>

      <section class="panel">
        <h2>岗位列表</h2>
        <table v-if="positions.length > 0" class="data-table" data-test="position-table">
          <thead>
            <tr>
              <th>岗位名称</th>
              <th>来源</th>
              <th>技能要求</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in positions" :key="row.positionId">
              <td>{{ row.title }}</td>
              <td>{{ row.source }}</td>
              <td>{{ row.skillRequirements }}</td>
              <td><span class="tag" :class="row.status === 'ENABLED' ? 'tag--ok' : ''">{{ row.status === 'ENABLED' ? '可匹配' : '已撤下' }}</span></td>
              <td>
                <button type="button" class="btn btn--small" @click="editPosition(row)">修改</button>
                <button type="button" class="btn btn--small" data-test="toggle-position" @click="toggleStatus(row)">
                  {{ row.status === 'ENABLED' ? '撤下' : '恢复' }}
                </button>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-else class="empty">暂无岗位。</p>
      </section>
    </template>

    <template v-else>
      <section class="panel" data-test="material-catalog">
        <h2>本人履历与作品</h2>
        <p v-if="catalog.length === 0" class="empty">暂无可选材料；课程已学与本人提交的作品会出现在这里。</p>
        <table v-else class="data-table">
          <thead>
            <tr>
              <th>类型</th>
              <th>材料</th>
              <th>说明</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in catalog" :key="`${row.materialType}:${row.refId}`">
              <td>{{ row.materialType === 'COURSE_PROGRESS' ? '课程进度' : '作品提交' }}</td>
              <td>{{ row.label }}</td>
              <td>{{ row.detail }}</td>
              <td>
                <button type="button" class="btn btn--small" data-test="select-material" @click="selectMaterial(row)">选入</button>
              </td>
            </tr>
          </tbody>
        </table>
      </section>

      <section class="panel" data-test="selected-material">
        <h2>已选求职材料（可移除）</h2>
        <p v-if="materials.length === 0" class="empty">尚未选择材料。</p>
        <div v-for="material in materials" :key="material.materialId" class="material-row">
          <span class="tag">{{ material.materialType === 'COURSE_PROGRESS' ? '课程' : '作品' }}</span>
          <span>{{ material.label }}</span>
          <button type="button" class="btn btn--small btn--danger" data-test="remove-material" @click="removeMaterial(material)">
            移除
          </button>
        </div>
      </section>

      <section class="panel">
        <h2>发起岗位匹配</h2>
        <form class="paper-form" @submit.prevent="submitMatch">
          <label class="field">
            <span class="field__label">平台岗位</span>
            <select v-model="matchForm.positionId">
              <option value="">选择平台岗位，可空</option>
              <option v-for="item in positions" :key="item.positionId" :value="item.positionId">
                {{ item.title }}（{{ item.source }}）
              </option>
            </select>
          </label>
          <label class="field">
            <span class="field__label">自填岗位要求</span>
            <textarea
              v-model="matchForm.jobRequirement"
              rows="2"
              data-test="job-requirement"
              placeholder="没有合适岗位时自行填写要求；与平台岗位二选一，两者都空时提示补充"
            ></textarea>
          </label>
          <button type="submit" class="btn btn--primary" :disabled="loading" data-test="match-job">开始匹配</button>
        </form>
      </section>

      <section v-if="result" class="panel" data-test="match-result">
        <h2>匹配结果（只返回本人）</h2>
        <p class="empty">
          岗位：{{ result.positionTitle ?? result.jobRequirement ?? '自填要求' }}
          <span v-if="result.positionSource">（来源：{{ result.positionSource }}）</span>
        </p>
        <span class="tag" :class="result.simulated ? '' : 'tag--ok'">{{ result.simulated ? '模拟服务结果' : '真实服务结果' }}</span>
        <p class="result-text">{{ result.resultText }}</p>
        <p><strong>匹配依据：</strong>{{ result.evidenceBasis }}</p>
        <p><strong>欠缺证据：</strong>{{ result.evidenceGaps }}</p>
        <p class="empty">本次只用材料：{{ result.materials.join('、') }}</p>
      </section>

      <section class="panel" data-test="match-history">
        <h2>历史匹配结果</h2>
        <p v-if="history.length === 0" class="empty">暂无匹配记录。</p>
        <div v-for="item in history" :key="item.id" class="material-row">
          <span class="empty mono">{{ item.createdAt }}</span>
          <span>{{ item.positionTitle ?? item.jobRequirement ?? '自填要求' }}</span>
          <span class="empty">{{ item.resultText }}</span>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.field-row {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
}

.actions {
  display: flex;
  gap: 10px;
}

.material-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  padding: 6px 0;
  border-bottom: 1px dashed var(--zx-line);
  font-size: 13px;
}

.result-text {
  white-space: pre-wrap;
}
</style>
