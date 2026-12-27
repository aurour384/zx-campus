<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { fetchClasses, fetchTeachers } from '../api/directory';
import { fetchCourseVersions, fetchOutlineItems } from '../api/course';
import {
  assignTeacher,
  cancelSession,
  createSession,
  createTrainingPlan,
  fetchAssignments,
  fetchSessionReschedules,
  fetchSessions,
  fetchTrainingPlans,
  rescheduleSession,
} from '../api/schedule';
import type {
  ClassView,
  CourseVersionView,
  OutlineItemView,
  RescheduleRecordView,
  SessionView,
  TeacherAssignmentView,
  TeacherView,
  TrainingPlanView,
} from '../types';

const classes = ref<ClassView[]>([]);
const teachers = ref<TeacherView[]>([]);
const versions = ref<CourseVersionView[]>([]);
const plans = ref<TrainingPlanView[]>([]);
const sessions = ref<SessionView[]>([]);
const assignments = ref<TeacherAssignmentView[]>([]);
const outlineItems = ref<OutlineItemView[]>([]);
const selectedPlanId = ref('');
const historyFor = ref<SessionView | null>(null);
const historyList = ref<RescheduleRecordView[]>([]);

const loading = ref(false);
const submitting = ref(false);
const error = ref('');
const formError = ref('');
const notice = ref('');

const planForm = reactive({ classId: '', courseVersionId: '', name: '' });
const assignmentForm = reactive({ outlineItemId: '', teacherId: '' });
const sessionForm = reactive({
  outlineItemId: '',
  teacherId: '',
  classroom: '',
  sessionDate: '',
  startTime: '09:00',
  endTime: '10:00',
});
const rescheduleTargets = reactive<Record<string, { classroom: string; sessionDate: string; startTime: string; endTime: string; reason: string }>>({});

const selectedPlan = computed(() =>
  plans.value.find(item => item.trainingPlanId === selectedPlanId.value) ?? null,
);
const lessons = computed(() =>
  outlineItems.value.filter(item => item.level === 'LESSON' && item.status === 'ACTIVE'),
);
const classNameOf = (id: string) => classes.value.find(item => item.classId === id)?.name ?? id;
const teacherNameOf = (id: string) => teachers.value.find(item => item.teacherId === id)?.name ?? id;
const lessonNameOf = (id: string) => outlineItems.value.find(item => item.itemId === id)?.name ?? id;
const activeTeachers = computed(() => teachers.value.filter(item => item.status === 'ACTIVE'));

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadPlanDetail(): Promise<void> {
  assignments.value = [];
  outlineItems.value = [];
  if (!selectedPlan.value) return;
  const [assignmentList, itemList] = await Promise.all([
    fetchAssignments(selectedPlan.value.trainingPlanId),
    fetchOutlineItems(selectedPlan.value.courseVersionId),
  ]);
  assignments.value = assignmentList;
  outlineItems.value = itemList;
}

async function loadAll(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    const [classList, teacherList, versionList, planList, sessionList] = await Promise.all([
      fetchClasses(),
      fetchTeachers(),
      fetchCourseVersions(),
      fetchTrainingPlans(),
      fetchSessions(),
    ]);
    classes.value = classList;
    teachers.value = teacherList;
    versions.value = versionList;
    plans.value = planList;
    sessions.value = sessionList;
    for (const session of sessionList) {
      if (!rescheduleTargets[session.sessionId]) {
        rescheduleTargets[session.sessionId] = {
          classroom: session.classroom,
          sessionDate: session.sessionDate,
          startTime: session.startTime,
          endTime: session.endTime,
          reason: '',
        };
      }
    }
    if (!planForm.courseVersionId) {
      planForm.courseVersionId = versionList.find(v => v.status === 'PUBLISHED')?.courseVersionId ?? '';
    }
    if (!selectedPlanId.value && planList.length > 0) {
      selectedPlanId.value = planList[0].trainingPlanId;
    }
    if (selectedPlanId.value && !planList.some(p => p.trainingPlanId === selectedPlanId.value)) {
      selectedPlanId.value = planList[0]?.trainingPlanId ?? '';
    }
    await loadPlanDetail();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function submitPlan(): Promise<void> {
  if (!planForm.classId || !planForm.courseVersionId || !planForm.name.trim()) {
    formError.value = '请选择班级、已发布课程版本并填写培养计划名称';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createTrainingPlan({
      classId: planForm.classId,
      courseVersionId: planForm.courseVersionId,
      name: planForm.name.trim(),
    });
    notice.value = `培养计划已建立：${created.name}（换版时旧计划归档，旧记录不改写）`;
    selectedPlanId.value = created.trainingPlanId;
    planForm.name = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitAssignment(): Promise<void> {
  if (!selectedPlan.value || !assignmentForm.outlineItemId || !assignmentForm.teacherId) {
    formError.value = '请选择培养计划、课题与在职教师';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    await assignTeacher({
      trainingPlanId: selectedPlan.value.trainingPlanId,
      outlineItemId: assignmentForm.outlineItemId,
      teacherId: assignmentForm.teacherId,
    });
    notice.value = `教师分工已保存：${teacherNameOf(assignmentForm.teacherId)} → ${lessonNameOf(assignmentForm.outlineItemId)}`;
    assignmentForm.outlineItemId = '';
    assignmentForm.teacherId = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitSession(): Promise<void> {
  if (!selectedPlan.value) {
    formError.value = '请先选择培养计划';
    return;
  }
  if (
    !sessionForm.outlineItemId ||
    !sessionForm.teacherId ||
    !sessionForm.classroom.trim() ||
    !sessionForm.sessionDate ||
    !sessionForm.startTime ||
    !sessionForm.endTime
  ) {
    formError.value = '请完整填写课题、教师、教室、日期与起止时间';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createSession({
      trainingPlanId: selectedPlan.value.trainingPlanId,
      outlineItemId: sessionForm.outlineItemId,
      teacherId: sessionForm.teacherId,
      classroom: sessionForm.classroom.trim(),
      sessionDate: sessionForm.sessionDate,
      startTime: sessionForm.startTime,
      endTime: sessionForm.endTime,
    });
    notice.value = `已排课：${created.sessionDate} ${created.startTime}-${created.endTime} ${created.classroom}`;
    sessionForm.classroom = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function changeSession(session: SessionView): Promise<void> {
  const target = rescheduleTargets[session.sessionId];
  if (!target || !target.classroom.trim() || !target.sessionDate
      || !target.startTime || !target.endTime || !target.reason.trim()) {
    formError.value = '请完整填写调课后的教室、日期、起止时间与调课原因';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const updated = await rescheduleSession(session.sessionId, {
      classroom: target.classroom.trim(),
      sessionDate: target.sessionDate,
      startTime: target.startTime,
      endTime: target.endTime,
      reason: target.reason.trim(),
    });
    notice.value = `场次已调课：${updated.sessionDate} ${updated.startTime}-${updated.endTime} ${updated.classroom}`;
    await loadAll();
    if (historyFor.value?.sessionId === session.sessionId) {
      historyList.value = await fetchSessionReschedules(session.sessionId);
    }
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function openHistory(session: SessionView): Promise<void> {
  historyFor.value = session;
  historyList.value = [];
  try {
    historyList.value = await fetchSessionReschedules(session.sessionId);
  } catch (err) {
    formError.value = messageOf(err);
  }
}

async function cancel(session: SessionView): Promise<void> {
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    await cancelSession(session.sessionId);
    notice.value = `场次 ${session.sessionId} 已取消（仅状态变更，已授内容保留）`;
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
  <div class="page">
    <header class="page__head">
      <h1 class="page__title">教学安排与授课场次</h1>
      <p class="page__lede">先给班级定培养计划，再分工、排课；改动只影响之后，已发生的记录不改写。</p>
    </header>

    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>
    <div v-if="formError" class="banner banner--error" role="alert">{{ formError }}</div>
    <div v-if="error" class="banner banner--error" role="alert">
      {{ error }}
      <button type="button" class="btn" @click="loadAll">重试</button>
    </div>

    <section class="panel">
      <div class="panel__head">
        <h2>培养计划</h2>
        <label class="inline-field">
          <span class="field__label">当前计划</span>
          <select v-model="selectedPlanId" data-test="plan-select" @change="loadPlanDetail">
            <option value="">请选择</option>
            <option v-for="plan in plans" :key="plan.trainingPlanId" :value="plan.trainingPlanId">
              {{ plan.name }} · {{ classNameOf(plan.classId) }}（{{ plan.status }}）
            </option>
          </select>
        </label>
      </div>
      <form class="paper-form" @submit.prevent="submitPlan">
        <label class="field">
          <span class="field__label">班级</span>
          <select v-model="planForm.classId" data-test="plan-class">
            <option value="">选择班级</option>
            <option v-for="item in classes" :key="item.classId" :value="item.classId">{{ item.name }}</option>
          </select>
        </label>
        <label class="field">
          <span class="field__label">课程版本</span>
          <select v-model="planForm.courseVersionId" data-test="plan-version">
            <option value="">选择已发布课程版本</option>
            <option v-for="version in versions.filter(v => v.status === 'PUBLISHED')" :key="version.courseVersionId" :value="version.courseVersionId">
              {{ version.versionCode }} · {{ version.name }}
            </option>
          </select>
        </label>
        <label class="field">
          <span class="field__label">计划名称</span>
          <input v-model="planForm.name" placeholder="如 2026 秋培养计划" data-test="plan-name" />
        </label>
        <button type="submit" class="btn btn--primary" :disabled="submitting" data-test="submit-plan">新建培养计划</button>
      </form>
      <p class="muted">换版只归档旧计划，不改写旧场次与旧授课记录；任教方向不等于访问权限。</p>
    </section>

    <div class="grid">
      <section class="panel">
        <h2>教师分工</h2>
        <form class="paper-form" @submit.prevent="submitAssignment">
          <label class="field">
            <span class="field__label">课题</span>
            <select v-model="assignmentForm.outlineItemId" data-test="assignment-lesson">
              <option value="">选择课题</option>
              <option v-for="lesson in lessons" :key="lesson.itemId" :value="lesson.itemId">{{ lesson.name }}</option>
            </select>
          </label>
          <label class="field">
            <span class="field__label">在职教师</span>
            <select v-model="assignmentForm.teacherId" data-test="assignment-teacher">
              <option value="">选择在职教师</option>
              <option v-for="teacher in activeTeachers" :key="teacher.teacherId" :value="teacher.teacherId">
                {{ teacher.name }}（{{ teacher.employeeNo }}）
              </option>
            </select>
          </label>
          <button type="submit" class="btn btn--primary" :disabled="submitting || !selectedPlan" data-test="submit-assignment">
            保存分工
          </button>
        </form>
        <p v-if="assignments.length === 0" class="empty">该计划暂无分工记录。</p>
        <ul v-else class="plain-list">
          <li v-for="item in assignments" :key="item.assignmentId">
            {{ lessonNameOf(item.outlineItemId) }} → {{ teacherNameOf(item.teacherId) }}
          </li>
        </ul>
      </section>

      <section class="panel">
        <h2>排一节课</h2>
        <form class="paper-form" @submit.prevent="submitSession">
          <label class="field">
            <span class="field__label">课题</span>
            <select v-model="sessionForm.outlineItemId" data-test="session-lesson">
              <option value="">选择课题</option>
              <option v-for="lesson in lessons" :key="lesson.itemId" :value="lesson.itemId">{{ lesson.name }}</option>
            </select>
          </label>
          <label class="field">
            <span class="field__label">教师</span>
            <select v-model="sessionForm.teacherId" data-test="session-teacher">
              <option value="">选择已分工教师</option>
              <option v-for="teacher in activeTeachers" :key="teacher.teacherId" :value="teacher.teacherId">
                {{ teacher.name }}（{{ teacher.employeeNo }}）
              </option>
            </select>
          </label>
          <label class="field">
            <span class="field__label">教室</span>
            <input v-model="sessionForm.classroom" placeholder="如 实训楼 301" data-test="session-classroom" />
          </label>
          <label class="field">
            <span class="field__label">日期</span>
            <input v-model="sessionForm.sessionDate" type="date" data-test="session-date" />
          </label>
          <div class="field-row">
            <label class="field">
              <span class="field__label">开始</span>
              <input v-model="sessionForm.startTime" type="time" data-test="session-start" />
            </label>
            <label class="field">
              <span class="field__label">结束</span>
              <input v-model="sessionForm.endTime" type="time" data-test="session-end" />
            </label>
          </div>
          <button type="submit" class="btn btn--primary" :disabled="submitting || !selectedPlan" data-test="submit-session">保存排课</button>
        </form>
        <p class="muted">同日时段重叠且班级/教师/教室任一相同时拒绝；首尾相接允许。</p>
      </section>
    </div>

    <section class="panel">
      <h2>场次列表</h2>
      <p v-if="loading" class="muted">加载中…</p>
      <p v-else-if="sessions.length === 0" class="empty">暂无排课场次，先在上方排一节课。</p>
      <table v-else class="data-table">
        <thead>
          <tr>
            <th>班级</th>
            <th>课题 / 教师</th>
            <th>日期与时段</th>
            <th>教室</th>
            <th>状态</th>
            <th>调课 / 取消</th>
            <th>留痕</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="session in sessions" :key="session.sessionId">
            <td>{{ classNameOf(session.classId) }}</td>
            <td>{{ lessonNameOf(session.outlineItemId) }} / {{ teacherNameOf(session.teacherId) }}</td>
            <td class="num">{{ session.sessionDate }} {{ session.startTime }}-{{ session.endTime }}</td>
            <td>{{ session.classroom }}</td>
            <td><span class="tag">{{ session.status }}</span></td>
            <td>
              <template v-if="session.status === 'SCHEDULED'">
                <div class="cell-form">
                  <input
                    v-model="rescheduleTargets[session.sessionId].classroom"
                    :data-test="`reschedule-classroom-${session.sessionId}`"
                    placeholder="教室"
                  />
                  <input v-model="rescheduleTargets[session.sessionId].sessionDate" type="date" />
                  <input v-model="rescheduleTargets[session.sessionId].startTime" type="time" />
                  <input v-model="rescheduleTargets[session.sessionId].endTime" type="time" />
                  <input
                    v-model="rescheduleTargets[session.sessionId].reason"
                    :data-test="`reschedule-reason-${session.sessionId}`"
                    placeholder="调课原因（必填）"
                  />
                  <button
                    type="button"
                    class="btn btn--small"
                    :disabled="submitting"
                    :data-test="`reschedule-${session.sessionId}`"
                    @click="changeSession(session)"
                  >
                    调课
                  </button>
                  <button
                    type="button"
                    class="btn btn--small btn--ghost"
                    :disabled="submitting"
                    :data-test="`cancel-${session.sessionId}`"
                    @click="cancel(session)"
                  >
                    取消
                  </button>
                </div>
              </template>
              <span v-else class="muted">已授或已取消场次不改写</span>
            </td>
            <td>
              <button
                type="button"
                class="btn btn--small"
                :data-test="`reschedule-history-${session.sessionId}`"
                @click="openHistory(session)"
              >
                调课记录
              </button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <section v-if="historyFor" class="panel" data-test="reschedule-history-panel">
      <div class="panel__head">
        <h2>调课记录：{{ lessonNameOf(historyFor.outlineItemId) }} {{ historyFor.sessionDate }}</h2>
        <button type="button" class="btn btn--small" @click="historyFor = null">收起</button>
      </div>
      <p v-if="historyList.length === 0" class="empty">暂无调课记录。</p>
      <table v-else class="data-table">
        <thead>
          <tr>
            <th>原时间</th>
            <th>原教室</th>
            <th>新时间</th>
            <th>新教室</th>
            <th>原因</th>
            <th>操作人</th>
            <th>记录时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="record in historyList" :key="record.rescheduleId">
            <td class="num">{{ record.oldSessionDate }} {{ record.oldStartTime }}-{{ record.oldEndTime }}</td>
            <td>{{ record.oldClassroom }}</td>
            <td class="num">{{ record.newSessionDate }} {{ record.newStartTime }}-{{ record.newEndTime }}</td>
            <td>{{ record.newClassroom }}</td>
            <td>{{ record.reason }}</td>
            <td>{{ record.operator }}</td>
            <td class="num">{{ record.createdAt }}</td>
          </tr>
        </tbody>
      </table>
    </section>
  </div>
</template>

<style scoped>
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

.paper-form .btn {
  align-self: flex-start;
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

.cell-form {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.cell-form input {
  width: 108px;
}

.plain-list {
  margin: 0;
  padding-left: 18px;
}

.plain-list li {
  margin-bottom: 6px;
}
</style>
