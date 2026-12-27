<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useAuthStore } from '@/modules/platform/stores/auth';
import {
  assignStudentClass,
  bindTeacherAccount,
  createClass,
  createStudent,
  createTeacher,
  fetchClasses,
  fetchRoster,
  fetchStudents,
  fetchTeachers,
  fetchUnassignedStudents,
} from '../api/directory';
import type { ClassView, RosterView, StudentView, TeacherView } from '../types';

const auth = useAuthStore();
/** TEACHER 只能读班级与名册，教师建档、学生档案等管理接口仅 ADMIN 放行。 */
const isAdmin = computed(() => auth.user?.activeRole === 'ADMIN');

const teachers = ref<TeacherView[]>([]);
const classes = ref<ClassView[]>([]);
const students = ref<StudentView[]>([]);
const unassignedStudents = ref<StudentView[]>([]);
const selectedClassId = ref('');
const roster = ref<RosterView | null>(null);

const loading = ref(false);
const submitting = ref(false);
const error = ref('');
const formError = ref('');
const notice = ref('');
const assignmentTargets = reactive<Record<string, string>>({});
const accountTargets = reactive<Record<string, string>>({});

const teacherForm = reactive({ employeeNo: '', name: '', accountId: '', teachingDirection: '' });
const classForm = reactive({ classCode: '', name: '', headTeacherId: '', courseVersionId: '' });
const studentForm = reactive({ studentNo: '', name: '', major: '', classId: '' });

function messageOf(err: unknown): string {
  return err instanceof Error && err.message ? err.message : '请求失败，请稍后重试';
}

async function loadRoster(): Promise<void> {
  if (!selectedClassId.value) {
    roster.value = null;
    return;
  }
  roster.value = await fetchRoster(selectedClassId.value);
}

async function loadAll(): Promise<void> {
  loading.value = true;
  error.value = '';
  try {
    if (isAdmin.value) {
      const [teacherList, classList, studentList, unassignedList] = await Promise.all([
        fetchTeachers(),
        fetchClasses(),
        fetchStudents(),
        fetchUnassignedStudents(),
      ]);
      teachers.value = teacherList;
      classes.value = classList;
      students.value = studentList;
      unassignedStudents.value = unassignedList;
    } else {
      // 教师角色只放行 /academic/classes 与名册；教师/学生管理接口会 403，不能一起 Promise.all。
      classes.value = await fetchClasses();
    }
    if (!selectedClassId.value && classes.value.length > 0) {
      selectedClassId.value = classes.value[0].classId;
    }
    await loadRoster();
  } catch (err) {
    error.value = messageOf(err);
  } finally {
    loading.value = false;
  }
}

async function submitTeacher(): Promise<void> {
  if (!teacherForm.employeeNo.trim() || !teacherForm.name.trim()) {
    formError.value = '工号与姓名不能为空';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createTeacher({
      employeeNo: teacherForm.employeeNo.trim(),
      name: teacherForm.name.trim(),
      accountId: teacherForm.accountId.trim() || undefined,
      teachingDirection: teacherForm.teachingDirection.trim() || undefined,
    });
    notice.value = `教师已建档：${created.name}（${created.employeeNo}）`;
    teacherForm.employeeNo = '';
    teacherForm.name = '';
    teacherForm.accountId = '';
    teacherForm.teachingDirection = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitClass(): Promise<void> {
  if (!classForm.classCode.trim() || !classForm.name.trim()) {
    formError.value = '班级编码与班级名称不能为空';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createClass({
      classCode: classForm.classCode.trim(),
      name: classForm.name.trim(),
      headTeacherId: classForm.headTeacherId.trim() || undefined,
      courseVersionId: classForm.courseVersionId.trim() || undefined,
    });
    notice.value = `班级已建立：${created.name}`;
    selectedClassId.value = created.classId;
    classForm.classCode = '';
    classForm.name = '';
    classForm.headTeacherId = '';
    classForm.courseVersionId = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function submitStudent(): Promise<void> {
  if (!studentForm.studentNo.trim() || !studentForm.name.trim()) {
    formError.value = '学号与姓名不能为空';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const created = await createStudent({
      studentNo: studentForm.studentNo.trim(),
      name: studentForm.name.trim(),
      major: studentForm.major.trim() || undefined,
      classId: studentForm.classId.trim() || undefined,
    });
    notice.value = created.unassigned
      ? `学生已建档，待分班：${created.name}`
      : `学生已建档：${created.name}`;
    studentForm.studentNo = '';
    studentForm.name = '';
    studentForm.major = '';
    studentForm.classId = '';
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function changeStudentClass(student: StudentView): Promise<void> {
  const target = assignmentTargets[student.studentId];
  if (!target) {
    formError.value = '请选择目标班级';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const updated = await assignStudentClass(student.studentId, target);
    const targetName = classes.value.find(item => item.classId === target)?.name ?? target;
    notice.value = `${updated.name} 当前班级已更新为 ${targetName}（旧记录未改写）`;
    await loadAll();
  } catch (err) {
    formError.value = messageOf(err);
  } finally {
    submitting.value = false;
  }
}

async function changeTeacherAccount(teacher: TeacherView): Promise<void> {
  const accountId = (accountTargets[teacher.teacherId] ?? '').trim();
  if (!accountId) {
    formError.value = '请输入要绑定的账号标识';
    return;
  }
  submitting.value = true;
  formError.value = '';
  notice.value = '';
  try {
    const updated = await bindTeacherAccount(teacher.teacherId, accountId);
    notice.value = `${updated.name} 已绑定账号 ${updated.accountId}`;
    accountTargets[teacher.teacherId] = '';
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
      <h1 class="page__title">师生档案与班级名册</h1>
      <p class="page__lede">在这里建档、调班，并核对每个班的人数与任课关系。</p>
    </header>

    <div v-if="notice" class="banner banner--ok" role="status">{{ notice }}</div>
    <div v-if="formError" class="banner banner--error" role="alert">{{ formError }}</div>
    <div v-if="error" class="banner banner--error" role="alert">
      {{ error }}
      <button type="button" class="btn" @click="loadAll">重试</button>
    </div>

    <section class="panel">
      <div class="panel__head">
        <h2>班级名册</h2>
        <label class="inline-field">
          <span class="field__label">选择班级</span>
          <select v-model="selectedClassId" data-test="class-select" @change="loadRoster">
            <option value="">请选择</option>
            <option v-for="item in classes" :key="item.classId" :value="item.classId">
              {{ item.name }}（{{ item.classCode }}）
            </option>
          </select>
        </label>
      </div>
      <p v-if="loading" class="muted">加载中…</p>
      <template v-else-if="roster">
        <p class="roster-meta">
          班主任：{{ roster.headTeacher ? roster.headTeacher.name : '未指定' }}
          <span class="muted">｜ 课程版本：{{ roster.classInfo.courseVersionId ?? '未绑定' }}</span>
        </p>
        <p v-if="roster.students.length === 0" class="empty">该班还没有学生。</p>
        <table v-else class="data-table">
          <thead>
            <tr>
              <th>学号</th>
              <th>姓名</th>
              <th>专业</th>
              <th>账号标识</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="student in roster.students" :key="student.studentId">
              <td class="num">{{ student.studentNo }}</td>
              <td>{{ student.name }}</td>
              <td>{{ student.major ?? '—' }}</td>
              <td>{{ student.accountId ?? '未绑定' }}</td>
            </tr>
          </tbody>
        </table>
      </template>
      <p v-else class="empty">还没有班级，先在下方「建班」建立第一个班。</p>

      <div v-if="isAdmin && unassignedStudents.length > 0" class="sub-block">
        <h3>待分班学生</h3>
        <p class="muted">未分班时只提示待安排，不展示其他班课表。</p>
        <div v-for="student in unassignedStudents" :key="student.studentId" class="assignment-row">
          <span class="num">{{ student.studentNo }} {{ student.name }}</span>
          <select v-model="assignmentTargets[student.studentId]" :data-test="`assign-${student.studentId}`">
            <option value="">选择班级</option>
            <option v-for="item in classes" :key="item.classId" :value="item.classId">{{ item.name }}</option>
          </select>
          <button type="button" class="btn" :disabled="submitting" @click="changeStudentClass(student)">分班</button>
        </div>
      </div>
    </section>

    <p v-if="!isAdmin" class="muted">
      当前角色仅可查看班级名册；教师建档、建班与分班由管理员操作。
    </p>

    <div v-if="isAdmin" class="grid">
      <section class="panel">
        <h2>教师建档</h2>
        <form class="paper-form" @submit.prevent="submitTeacher">
          <label class="field">
            <span class="field__label">工号 <b class="req">*</b></span>
            <input v-model="teacherForm.employeeNo" data-test="teacher-employee-no" placeholder="如 T2001" />
          </label>
          <label class="field">
            <span class="field__label">姓名 <b class="req">*</b></span>
            <input v-model="teacherForm.name" data-test="teacher-name" placeholder="教师姓名" />
          </label>
          <label class="field">
            <span class="field__label">账号标识（可选）</span>
            <input v-model="teacherForm.accountId" placeholder="登录账号，可稍后绑定" />
          </label>
          <label class="field">
            <span class="field__label">任教方向（可选）</span>
            <input v-model="teacherForm.teachingDirection" placeholder="如 Java 后端" />
          </label>
          <button type="submit" class="btn btn--primary" :disabled="submitting" data-test="submit-teacher">
            新建教师
          </button>
        </form>
        <p v-if="teachers.length === 0" class="empty">还没有教师档案。</p>
        <div v-else>
          <div v-for="teacher in teachers" :key="teacher.teacherId" class="assignment-row">
            <span>
              {{ teacher.employeeNo }} · {{ teacher.name }}
              <span class="muted">（{{ teacher.teachingDirection ?? '未填方向' }}，账号 {{ teacher.accountId ?? '未绑定' }}）</span>
            </span>
            <input
              v-model="accountTargets[teacher.teacherId]"
              :data-test="`bind-account-${teacher.teacherId}`"
              placeholder="改绑账号标识"
            />
            <button
              type="button"
              class="btn"
              :disabled="submitting"
              :data-test="`submit-bind-${teacher.teacherId}`"
              @click="changeTeacherAccount(teacher)"
            >
              改绑账号
            </button>
          </div>
        </div>
      </section>

      <section class="panel">
        <h2>建班</h2>
        <form class="paper-form" @submit.prevent="submitClass">
          <label class="field">
            <span class="field__label">班级编码 <b class="req">*</b></span>
            <input v-model="classForm.classCode" data-test="class-code" placeholder="如 C1001" />
          </label>
          <label class="field">
            <span class="field__label">班级名称 <b class="req">*</b></span>
            <input v-model="classForm.name" data-test="class-name" placeholder="如 2026 秋-Java 全栈班" />
          </label>
          <label class="field">
            <span class="field__label">班主任编号（可选）</span>
            <input v-model="classForm.headTeacherId" placeholder="教师编号" />
          </label>
          <label class="field">
            <span class="field__label">课程版本编号（可选）</span>
            <input v-model="classForm.courseVersionId" placeholder="版本编号" />
          </label>
          <button type="submit" class="btn btn--primary" :disabled="submitting" data-test="submit-class">
            新建班级
          </button>
        </form>
        <p v-if="classes.length === 0" class="empty">还没有班级。</p>
        <table v-else class="data-table">
          <thead>
            <tr>
              <th>编码</th>
              <th>名称</th>
              <th>班主任</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="item in classes" :key="item.classId">
              <td class="num">{{ item.classCode }}</td>
              <td>{{ item.name }}</td>
              <td>{{ item.headTeacherId ?? '未指定' }}</td>
            </tr>
          </tbody>
        </table>
      </section>

      <section class="panel">
        <h2>学生建档与转班</h2>
        <form class="paper-form" @submit.prevent="submitStudent">
          <label class="field">
            <span class="field__label">学号 <b class="req">*</b></span>
            <input v-model="studentForm.studentNo" data-test="student-no" placeholder="如 S3001" />
          </label>
          <label class="field">
            <span class="field__label">姓名 <b class="req">*</b></span>
            <input v-model="studentForm.name" data-test="student-name" placeholder="学生姓名" />
          </label>
          <label class="field">
            <span class="field__label">专业（可选）</span>
            <input v-model="studentForm.major" placeholder="如 软件工程" />
          </label>
          <label class="field">
            <span class="field__label">班级编号（可留空待分班）</span>
            <input v-model="studentForm.classId" placeholder="班级编号" />
          </label>
          <button type="submit" class="btn btn--primary" :disabled="submitting" data-test="submit-student">
            新建学生
          </button>
        </form>
        <p v-if="students.length === 0" class="empty">还没有学生档案。</p>
        <div v-else v-for="student in students" :key="student.studentId" class="assignment-row">
          <span class="num">{{ student.studentNo }} · {{ student.name }}（{{ student.classId ?? '待分班' }}）</span>
          <select v-model="assignmentTargets[student.studentId]" :data-test="`transfer-${student.studentId}`">
            <option value="">选择目标班级</option>
            <option v-for="item in classes" :key="item.classId" :value="item.classId">{{ item.name }}</option>
          </select>
          <button type="button" class="btn" :disabled="submitting" @click="changeStudentClass(student)">分班 / 转班</button>
        </div>
      </section>
    </div>

    <footer v-if="isAdmin" class="page__foot">
      当前 {{ classes.length }} 个班级 · {{ teachers.length }} 位老师 · {{ students.length }} 名学生 · 新增与调整保存后立即生效
    </footer>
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

.panel h3 {
  margin: 16px 0 8px;
  font-size: 14px;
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

.roster-meta {
  margin: 0 0 8px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(320px, 1fr));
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

.form input,
.form select {
  width: 100%;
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

.sub-block {
  margin-top: 12px;
  padding-top: 8px;
  border-top: 1px solid var(--zx-line);
}

.assignment-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 6px 0;
}
</style>
