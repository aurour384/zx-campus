<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import {
  createAiSkill,
  createAiSkillVersion,
  fetchAiSkillDetail,
  fetchAiSkills,
  testAiSkillVersion,
} from '../api/aiSkills';
import type { AiSkill, AiSkillStatus, AiSkillVersion, CreateAiSkillPayload } from '../types';
import { formatDateTime } from '../utils/format';

type TagType = 'primary' | 'success' | 'info' | 'warning' | 'danger';

const STATUS_LABELS: Record<AiSkillStatus, string> = {
  DRAFT: '草稿',
  TEST_PASSED: '测试通过',
  TEST_FAILED: '测试失败',
  PUBLISHED: '已发布',
  DISABLED: '已停用',
};

const STATUS_TAG_TYPES: Record<AiSkillStatus, TagType> = {
  DRAFT: 'info',
  TEST_PASSED: 'success',
  TEST_FAILED: 'danger',
  PUBLISHED: 'primary',
  DISABLED: 'warning',
};

const skills = ref<AiSkill[]>([]);
const loading = ref(false);
const error = ref('');

const tester = ref('tester-01');
const testingKey = ref('');

const createOpen = ref(false);
const createSubmitting = ref(false);
const createError = ref('');
const createForm = reactive({
  agentCode: 'ACHIEVEMENT_AGENT',
  agentName: '教学辅助智能体',
  skillCode: '',
  name: '',
  purpose: '',
  allowedMaterials: '',
  returnTarget: '',
});

const detailOpen = ref(false);
const detail = ref<AiSkill | null>(null);
const detailLoading = ref(false);
const detailError = ref('');
const newVersion = ref('');
const newConfig = ref('');
const versionBusy = ref(false);

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

function statusLabel(status: AiSkillStatus | null): string {
  return status ? STATUS_LABELS[status] : '—';
}

function statusTagType(status: AiSkillStatus | null): TagType {
  return status ? STATUS_TAG_TYPES[status] : 'info';
}

function isFrozen(status: AiSkillStatus): boolean {
  return status === 'PUBLISHED' || status === 'DISABLED';
}

async function loadSkills(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    skills.value = await fetchAiSkills();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function loadDetail(skillId: number): Promise<void> {
  detailLoading.value = true;
  detailError.value = '';
  try {
    detail.value = await fetchAiSkillDetail(skillId);
  } catch (err) {
    detailError.value = messageOf(err);
  } finally {
    detailLoading.value = false;
  }
}

async function openDetail(row: AiSkill): Promise<void> {
  detailOpen.value = true;
  detail.value = null;
  newVersion.value = '';
  newConfig.value = '';
  await loadDetail(row.id);
}

function openCreate(): void {
  createError.value = '';
  createOpen.value = true;
}

async function submitCreate(): Promise<void> {
  if (!createForm.agentCode.trim() || !createForm.agentName.trim() || !createForm.skillCode.trim()
    || !createForm.name.trim() || !createForm.purpose.trim()) {
    createError.value = '智能体编码、智能体名称、技能编码、名称、用途不能为空';
    return;
  }
  createSubmitting.value = true;
  createError.value = '';
  const payload: CreateAiSkillPayload = {
    agentCode: createForm.agentCode.trim(),
    agentName: createForm.agentName.trim(),
    skillCode: createForm.skillCode.trim(),
    name: createForm.name.trim(),
    purpose: createForm.purpose.trim(),
    allowedMaterials: createForm.allowedMaterials.trim() || undefined,
    returnTarget: createForm.returnTarget.trim() || undefined,
  };
  try {
    await createAiSkill(payload);
    ElMessage.success('已新增技能目录项');
    createOpen.value = false;
    await loadSkills();
  } catch (err) {
    createError.value = messageOf(err);
  } finally {
    createSubmitting.value = false;
  }
}

async function submitVersion(): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!newVersion.value.trim()) {
    ElMessage.error('请填写版本号');
    return;
  }
  versionBusy.value = true;
  try {
    detail.value = await createAiSkillVersion(detail.value.id, {
      version: newVersion.value.trim(),
      configText: newConfig.value.trim() || undefined,
    });
    newVersion.value = '';
    newConfig.value = '';
    ElMessage.success('已创建版本草稿');
    await loadSkills();
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    versionBusy.value = false;
  }
}

async function doTest(version: AiSkillVersion): Promise<void> {
  if (!detail.value) {
    return;
  }
  if (!tester.value.trim()) {
    ElMessage.error('请填写测试人');
    return;
  }
  const skillId = detail.value.id;
  testingKey.value = `${skillId}@${version.version}`;
  try {
    const result = await testAiSkillVersion(skillId, version.version, tester.value.trim());
    detail.value = await fetchAiSkillDetail(skillId);
    await loadSkills();
    if (result.status === 'TEST_PASSED') {
      ElMessage.success(`版本 ${version.version} 单项测试通过`);
    } else {
      ElMessage.warning(`版本 ${version.version} 测试失败：${result.testFailureReason ?? '未知原因'}`);
    }
  } catch (err) {
    ElMessage.error(messageOf(err));
  } finally {
    testingKey.value = '';
  }
}

onMounted(() => {
  void loadSkills();
});
</script>

<template>
  <header class="page__head">
    <h1 class="page__title">AI 技能</h1>
    <p class="page__lede">技能版本、发布与单项测试；能力执行为模拟服务。</p>
  </header>


  <section class="page">
    <div class="page-head">
      <div class="title-row">
        <h1 class="page-title">智能体与技能目录</h1>
        <el-tag type="warning" effect="plain" size="small">能力执行为模拟服务</el-tag>
      </div>
      <el-button type="primary" @click="openCreate">新增技能</el-button>
    </div>

    <div v-if="error" class="state-block state-error">
      <span>技能目录加载失败：{{ error }}</span>
      <el-button size="small" @click="loadSkills">重试</el-button>
    </div>
    <div v-else-if="loading && skills.length === 0" class="state-block">正在加载技能目录…</div>
    <el-table
      v-else
      v-loading="loading"
      :data="skills"
      class="skill-table"
      empty-text="暂无技能，可点击「新增技能」创建目录项"
    >
      <el-table-column label="智能体" min-width="150">
        <template #default="{ row }">
          <div class="cell-main">{{ row.agentName }}</div>
          <div class="cell-sub">{{ row.agentCode }}</div>
        </template>
      </el-table-column>
      <el-table-column label="技能" min-width="170">
        <template #default="{ row }">
          <div class="cell-main">{{ row.name }}</div>
          <div class="cell-sub">{{ row.skillCode }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="purpose" label="用途" min-width="200" show-overflow-tooltip />
      <el-table-column label="可用材料" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.allowedMaterials ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="返回位置" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.returnTarget ?? '—' }}</template>
      </el-table-column>
      <el-table-column label="当前发布版" width="110">
        <template #default="{ row }">
          <el-tag v-if="row.publishedVersion" type="primary" effect="light">{{ row.publishedVersion }}</el-tag>
          <span v-else class="cell-sub">未发布</span>
        </template>
      </el-table-column>
      <el-table-column label="最新版本" width="140">
        <template #default="{ row }">
          <template v-if="row.latestVersion">
            <div class="cell-main">{{ row.latestVersion }}</div>
            <el-tag :type="statusTagType(row.latestStatus)" effect="light" size="small">
              {{ statusLabel(row.latestStatus) }}
            </el-tag>
          </template>
          <span v-else class="cell-sub">暂无版本</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="80" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">版本</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-drawer v-model="detailOpen" size="760px" :title="detail ? `${detail.name} · 版本与单项测试` : '技能版本'">
      <div v-if="detailLoading && !detail" class="state-block">正在加载技能详情…</div>
      <div v-else-if="detailError" class="state-block state-error">
        <span>技能详情加载失败：{{ detailError }}</span>
        <el-button size="small" @click="detail && loadDetail(detail.id)">重试</el-button>
      </div>
      <template v-else-if="detail">
        <el-descriptions :column="2" border class="detail-desc">
          <el-descriptions-item label="智能体">{{ detail.agentName }}（{{ detail.agentCode }}）</el-descriptions-item>
          <el-descriptions-item label="技能编码">{{ detail.skillCode }}</el-descriptions-item>
          <el-descriptions-item label="用途" :span="2">{{ detail.purpose }}</el-descriptions-item>
          <el-descriptions-item label="可用材料">{{ detail.allowedMaterials ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="返回位置">{{ detail.returnTarget ?? '—' }}</el-descriptions-item>
          <el-descriptions-item label="当前发布版">{{ detail.publishedVersion ?? '未发布' }}</el-descriptions-item>
          <el-descriptions-item label="版本数">{{ detail.versions.length }}</el-descriptions-item>
        </el-descriptions>

        <div class="action-block">
          <h3 class="action-title">新增版本草稿</h3>
          <div class="action-row">
            <el-input v-model="newVersion" class="version-input" placeholder="版本号，如 v1.1" />
            <el-input v-model="newConfig" class="config-input" placeholder="版本配置说明（可选）" />
            <el-button type="primary" :loading="versionBusy" @click="submitVersion">创建草稿</el-button>
          </div>
          <div class="action-hint">新版本从草稿开始，需单项测试通过后才能用于编排发布；测试失败保留原因且不替换当前发布版</div>
        </div>

        <div class="action-row tester-row">
          <span class="action-hint">测试人</span>
          <el-input v-model="tester" class="tester-input" placeholder="测试人账号" />
        </div>

        <el-table :data="detail.versions" size="small" empty-text="暂无版本，请先创建草稿">
          <el-table-column prop="version" label="版本" width="80" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }">
              <el-tag :type="statusTagType(row.status)" effect="light" size="small">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="配置说明" min-width="120">
            <template #default="{ row }">{{ row.configText ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="测试结果 / 失败原因" min-width="220">
            <template #default="{ row }">
              <pre v-if="row.testOutput" class="output-pre">{{ row.testOutput }}</pre>
              <span v-else-if="row.testFailureReason" class="error-text">{{ row.testFailureReason }}</span>
              <span v-else class="cell-sub">—</span>
            </template>
          </el-table-column>
          <el-table-column label="测试人" width="100">
            <template #default="{ row }">{{ row.testedBy ?? '—' }}</template>
          </el-table-column>
          <el-table-column label="测试时间" width="140">
            <template #default="{ row }">{{ formatDateTime(row.testedAt, true) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="80">
            <template #default="{ row }">
              <el-button
                link
                type="primary"
                :disabled="isFrozen(row.status)"
                :loading="testingKey === `${detail.id}@${row.version}`"
                @click="doTest(row)"
              >
                单项测试
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </template>
    </el-drawer>

    <el-dialog v-model="createOpen" title="新增技能" width="560px">
      <div class="create-form">
        <label class="form-item">
          <span class="form-label">智能体编码</span>
          <el-input v-model="createForm.agentCode" />
        </label>
        <label class="form-item">
          <span class="form-label">智能体名称</span>
          <el-input v-model="createForm.agentName" />
        </label>
        <label class="form-item">
          <span class="form-label">技能编码</span>
          <el-input v-model="createForm.skillCode" placeholder="如 LESSON_PLAN_REVIEW" />
        </label>
        <label class="form-item">
          <span class="form-label">技能名称</span>
          <el-input v-model="createForm.name" placeholder="如 教案检查" />
        </label>
        <label class="form-item">
          <span class="form-label">用途</span>
          <el-input v-model="createForm.purpose" placeholder="如 检查教案是否符合教学要求" />
        </label>
        <label class="form-item">
          <span class="form-label">可用材料</span>
          <el-input v-model="createForm.allowedMaterials" placeholder="如 教案正文、课程目录" />
        </label>
        <label class="form-item">
          <span class="form-label">返回位置</span>
          <el-input v-model="createForm.returnTarget" placeholder="如 lessonPlan.reviewResult" />
        </label>
        <div v-if="createError" class="state-error form-error">{{ createError }}</div>
      </div>
      <template #footer>
        <el-button @click="createOpen = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreate">保存</el-button>
      </template>
    </el-dialog>
  </section>
</template>

<style scoped>
.page {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: var(--zx-ink);
}

.state-block {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 20px;
  border-radius: 8px;
  background: var(--zx-paper);
  border: 1px solid var(--zx-line);
  color: var(--zx-soft);
}

.state-error {
  color: #b42318;
  border-color: #f3c4c0;
  background: #fff7f6;
}

.skill-table {
  border-radius: 8px;
  overflow: hidden;
}

.cell-main {
  color: var(--zx-ink);
  font-weight: 500;
}

.cell-sub {
  color: var(--zx-soft);
  font-size: 12px;
}

.detail-desc {
  margin-bottom: 16px;
}

.action-block {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.action-title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
}

.action-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.action-hint {
  font-size: 12px;
  color: var(--zx-soft);
}

.version-input {
  width: 160px;
}

.config-input {
  flex: 1;
}

.tester-row {
  margin-bottom: 12px;
}

.tester-input {
  width: 160px;
}

.output-pre {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: inherit;
  font-size: 12px;
  line-height: 18px;
}

.error-text {
  color: #b42318;
  font-size: 12px;
}

.create-form {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.form-item {
  display: flex;
  align-items: center;
  gap: 10px;
}

.form-label {
  flex: 0 0 76px;
  font-size: 13px;
  color: var(--zx-soft);
}

.form-error {
  padding: 8px 12px;
  border-radius: 6px;
  font-size: 12px;
}
</style>
