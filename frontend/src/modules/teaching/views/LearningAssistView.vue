<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useAuthStore } from '@/modules/platform/stores/auth';
import {
  askLearningAssist,
  fetchJobMaterialCatalog,
  fetchJobPositions,
  fetchLearningAssistRecords,
  fetchMyJobMaterials,
  removeJobMaterial,
  selectJobMaterial,
} from '../api/teaching';
import type { JobMaterialCandidateView, JobMaterialView, JobPositionView, LearningAssistRecordView } from '../types';

type TabKey = 'qa' | 'interview' | 'resume';

const TABS: Array<{ key: TabKey; label: string; hint: string }> = [
  { key: 'qa', label: '学习答疑', hint: '提出学习问题，只用所选课程与作品回答，并列明依据与缺口' },
  { key: 'interview', label: '模拟面试', hint: '选择平台岗位或填写岗位要求后进行模拟面试' },
  { key: 'resume', label: '简历辅助', hint: '只用所选经历与作品整理简历表述，不虚构经历' },
];

const auth = useAuthStore();
const isStudent = computed(() => auth.user?.activeRole === 'STUDENT');

const error = ref('');
const notice = ref('');
const loading = ref(false);

const activeTab = ref<TabKey>('qa');
const catalog = ref<JobMaterialCandidateView[]>([]);
const materials = ref<JobMaterialView[]>([]);
const positions = ref<JobPositionView[]>([]);
const result = ref<LearningAssistRecordView | null>(null);
const history = ref<LearningAssistRecordView[]>([]);

const forms = reactive({
  qa: { question: '' },
  interview: { positionId: '', requirement: '' },
  resume: { note: '' },
});
const candidateKey = ref('');

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function currentHint(): string {
  return TABS.find((item) => item.key === activeTab.value)?.hint ?? '';
}

async function loadHistory(): Promise<void> {
  history.value = await fetchLearningAssistRecords(activeTab.value.toUpperCase());
}

async function bootstrap(): Promise<void> {
  if (!isStudent.value) {
    return;
  }
  error.value = '';
  try {
    const [catalogList, materialList, positionList, records] = await Promise.all([
      fetchJobMaterialCatalog(),
      fetchMyJobMaterials(),
      fetchJobPositions(),
      fetchLearningAssistRecords(activeTab.value.toUpperCase()),
    ]);
    catalog.value = catalogList;
    materials.value = materialList;
    positions.value = positionList;
    history.value = records;
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function addMaterial(): Promise<void> {
  const [materialType, refId] = candidateKey.value.split(':');
  if (!materialType || !refId) {
    return;
  }
  error.value = '';
  notice.value = '';
  try {
    await selectJobMaterial(materialType, refId);
    candidateKey.value = '';
    materials.value = await fetchMyJobMaterials();
    notice.value = '已选入材料';
  } catch (err) {
    error.value = messageOf(err);
  }
}

async function removeMaterial(material: JobMaterialView): Promise<void> {
  error.value = '';
  notice.value = '';
  try {
    await removeJobMaterial(material.materialId);
    materials.value = await fetchMyJobMaterials();
    notice.value = `已移除：${material.label}`;
  } catch (err) {
    error.value = messageOf(err);
  }
}

function validate(tab: TabKey): string {
  if (materials.value.length === 0) {
    return '请先选入至少一项本人材料';
  }
  if (tab === 'qa' && !forms.qa.question.trim()) {
    return '请填写答疑问题';
  }
  if (tab === 'interview' && !forms.interview.positionId && !forms.interview.requirement.trim()) {
    return '请选择平台岗位或填写岗位要求';
  }
  return '';
}

async function submit(tab: TabKey): Promise<void> {
  error.value = '';
  notice.value = '';
  const invalid = validate(tab);
  if (invalid) {
    error.value = invalid;
    return;
  }
  loading.value = true;
  try {
    result.value = await askLearningAssist(tab, {
      materialIds: materials.value.map((item) => item.materialId),
      inputText: tab === 'qa' ? forms.qa.question.trim() : undefined,
      positionId: tab === 'interview' ? forms.interview.positionId || undefined : undefined,
      jobRequirement: tab === 'interview' ? forms.interview.requirement.trim() || undefined : undefined,
    });
    notice.value = '结果只返回本人；请核对依据与欠缺证据';
    await loadHistory();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function handleTabChange(): Promise<void> {
  result.value = null;
  notice.value = '';
  error.value = '';
  if (!isStudent.value) {
    return;
  }
  try {
    await loadHistory();
  } catch (err) {
    error.value = messageOf(err);
  }
}

onMounted(bootstrap);
</script>

<template>
  <section class="assist-page">
    <header class="page-head">
      <div>
        <h2>学习与求职辅助</h2>
        <p class="page-sub">
          答疑、模拟面试、简历辅助可单独开展；发起前请核对本次使用的课程、履历与作品，可随时移除。
          结果只返回本人，并列明依据与欠缺证据，不虚构经历、不引用同学作品或整班录屏。
        </p>
      </div>
    </header>

    <el-alert v-if="!isStudent" title="本页仅学生可使用；教师与管理员请使用教学管理与监督功能" type="info" show-icon :closable="false" class="hint" />
    <el-alert v-else-if="error" :title="error" type="error" show-icon :closable="false" class="hint" />
    <el-alert v-if="notice" :title="notice" type="success" show-icon :closable="false" class="hint" />

    <template v-if="isStudent">
      <div class="block" data-test="materials">
        <h3>本次使用的本人材料</h3>
        <p v-if="materials.length === 0" class="empty">尚未选择材料；请先从下方候选中选入</p>
        <div v-for="material in materials" :key="material.materialId" class="row">
          <el-tag size="small" type="info">{{ material.materialType === 'COURSE_PROGRESS' ? '课程' : '作品' }}</el-tag>
          <span>{{ material.label }}</span>
          <el-button link type="danger" data-test="remove-material" @click="removeMaterial(material)">移除</el-button>
        </div>
        <div class="row">
          <el-select v-model="candidateKey" placeholder="从本人已学课程与本人作品中选入" style="width: 360px" data-test="material-candidate">
            <el-option
              v-for="item in catalog"
              :key="`${item.materialType}:${item.refId}`"
              :label="item.label"
              :value="`${item.materialType}:${item.refId}`"
            />
          </el-select>
          <el-button data-test="add-material" @click="addMaterial">选入</el-button>
          <span class="empty">也可以在「求职材料与岗位」页维护同一份材料清单</span>
        </div>
      </div>

      <el-tabs v-model="activeTab" data-test="learning-tabs" @tab-change="handleTabChange">
        <el-tab-pane v-for="tab in TABS" :key="tab.key" :label="tab.label" :name="tab.key" />
      </el-tabs>
      <p class="hint-text">{{ currentHint() }}</p>

      <div v-if="activeTab === 'qa'" class="form-card">
        <h3>学习答疑</h3>
        <el-input
          v-model="forms.qa.question"
          type="textarea"
          :rows="3"
          data-test="qa-question"
          placeholder="写下你的学习问题，例如：组件之间如何传递状态？"
        />
        <el-button type="primary" :loading="loading" data-test="submit-qa" @click="submit('qa')">发起答疑</el-button>
      </div>

      <div v-else-if="activeTab === 'interview'" class="form-card">
        <h3>模拟面试</h3>
        <el-form label-width="110px">
          <el-form-item label="平台岗位">
            <el-select v-model="forms.interview.positionId" placeholder="选择平台岗位，可空" clearable style="width: 320px" data-test="interview-position">
              <el-option
                v-for="item in positions"
                :key="item.positionId"
                :label="`${item.title}（${item.source}）`"
                :value="item.positionId"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="自填岗位要求">
            <el-input
              v-model="forms.interview.requirement"
              type="textarea"
              :rows="2"
              data-test="interview-requirement"
              placeholder="没有合适岗位时填写岗位要求；与平台岗位二选一"
            />
          </el-form-item>
        </el-form>
        <el-button type="primary" :loading="loading" data-test="submit-interview" @click="submit('interview')">开始模拟面试</el-button>
      </div>

      <div v-else class="form-card">
        <h3>简历辅助</h3>
        <p class="empty">只用本次选定的课程与作品整理表述，不会补写未提供的经历。</p>
        <el-button type="primary" :loading="loading" data-test="submit-resume" @click="submit('resume')">生成简历辅助</el-button>
      </div>

      <div v-if="result" class="block" data-test="assist-result">
        <h3>辅助结果（只返回本人）</h3>
        <el-tag size="small" :type="result.simulated ? 'info' : 'success'" data-test="result-source">
          {{ result.simulated ? '模拟服务结果' : '真实服务结果' }}
        </el-tag>
        <p v-if="result.positionTitle || result.jobRequirement" class="empty">
          岗位：{{ result.positionTitle ?? result.jobRequirement }}
          <span v-if="result.positionSource">（来源：{{ result.positionSource }}）</span>
        </p>
        <p class="result-text">{{ result.resultText }}</p>
        <p><strong>依据：</strong>{{ result.evidenceBasis }}</p>
        <p><strong>欠缺证据：</strong>{{ result.evidenceGaps }}</p>
        <p class="empty">本次只用材料：{{ result.selectedMaterials.join('、') }}</p>
      </div>

      <div class="block" data-test="assist-history">
        <h3>历史记录（{{ activeTab === 'qa' ? '学习答疑' : activeTab === 'interview' ? '模拟面试' : '简历辅助' }}）</h3>
        <p v-if="history.length === 0" class="empty">暂无记录</p>
        <div v-for="item in history" :key="item.id" class="row">
          <span class="empty">{{ item.createdAt }}</span>
          <el-tag size="small" :type="item.simulated ? 'info' : 'success'">{{ item.simulated ? '模拟' : '真实' }}</el-tag>
          <span>{{ item.resultText }}</span>
        </div>
      </div>
    </template>
  </section>
</template>

<style scoped>
.assist-page {
  max-width: 1080px;
}

.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.page-sub {
  margin: 4px 0 0;
  color: var(--zx-soft);
  font-size: 13px;
}

.hint {
  margin: 12px 0;
}

.hint-text {
  margin: 4px 0 12px;
  color: var(--zx-soft);
  font-size: 13px;
}

.form-card {
  padding: 16px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
  margin-top: 12px;
}

.form-card .el-button {
  margin-top: 12px;
}

.block {
  margin-top: 20px;
}

.row {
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

.empty {
  color: var(--zx-soft);
  font-size: 13px;
}
</style>
