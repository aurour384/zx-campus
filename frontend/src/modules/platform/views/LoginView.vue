<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '../stores/auth';
import { resolveRedirectTarget } from '../utils/redirect';
import { doorOf, rememberLastDoor } from '../utils/roleMeta';
import { applyRole, applyTheme, readStoredTheme, saveTheme, type RoleCode, type ZxTheme } from '../utils/theme';

const props = defineProps<{ role: RoleCode }>();

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();

const door = computed(() => doorOf(props.role));
const theme = ref<ZxTheme>(readStoredTheme());
const night = computed(() => theme.value === 'night');

// 演示账号只在开发构建或显式开启演示开关时出现，且只列当前端的样例。
const demoPassword = 'Zx@12345';
const demoByRole: Record<RoleCode, Array<{ role: string; username: string }>> = {
  ADMIN: [{ role: '管理员', username: 'admin' }],
  TEACHER: [
    { role: '教师', username: 'teacher' },
    { role: '教师 2', username: 'teacher2' },
  ],
  STUDENT: [
    { role: '学生', username: 'student' },
    { role: '学生 2', username: 'student2' },
  ],
};
const demoAccounts =
  import.meta.env.DEV || import.meta.env.VITE_SHOW_DEMO_ACCOUNTS === 'true' ? demoByRole[props.role] : [];

const form = reactive({ username: '', password: '' });
const fieldErrors = reactive({ username: '', password: '' });
const submitting = ref(false);
const errorMessage = ref('');
const showPassword = ref(false);
const accountInput = ref<HTMLInputElement | null>(null);
const passwordInput = ref<HTMLInputElement | null>(null);

function clearFieldError(key: 'username' | 'password'): void {
  fieldErrors[key] = '';
}

function fillDemo(account: { role: string; username: string }): void {
  form.username = account.username;
  form.password = demoPassword;
  errorMessage.value = '';
}

// 演示模式下从身份选择页进入某端时，直接带上该端的首个演示账号，免去重复输入。
if (demoAccounts.length > 0) {
  fillDemo(demoAccounts[0]);
}

function toggleTheme(): void {
  theme.value = night.value ? 'paper' : 'night';
  saveTheme(theme.value);
}

onMounted(() => {
  applyRole(props.role);
  applyTheme(theme.value);
  // 到达专属表单即视为已选该端，返回选择页时把焦点还给对应门笺。
  rememberLastDoor(props.role);
  void nextTick(() => accountInput.value?.focus());
});

async function submit(): Promise<void> {
  if (submitting.value) {
    return;
  }
  errorMessage.value = '';
  fieldErrors.username = '';
  fieldErrors.password = '';
  if (!form.username.trim()) {
    fieldErrors.username = `请输入${door.value.accountLabel}`;
    accountInput.value?.focus();
    return;
  }
  if (!form.password) {
    fieldErrors.password = '请输入密码';
    passwordInput.value?.focus();
    return;
  }
  submitting.value = true;
  try {
    const current = await auth.login({ username: form.username.trim(), password: form.password });
    if (!current.roles.includes(props.role)) {
      // 凭据有效但端不匹配：不建立错误身份的会话，留在当前表单。
      await auth.logout();
      form.password = '';
      errorMessage.value = `该账号无法登录${door.value.label}，请核对账号或返回选择身份。`;
      passwordInput.value?.focus();
      return;
    }
    if (current.activeRole !== props.role) {
      // 多身份账号只启用所选且已获授权的身份。
      await auth.switchRole(props.role);
    }
    await router.replace(resolveRedirectTarget(route.query.redirect));
  } catch (error) {
    errorMessage.value = error instanceof Error && error.message ? error.message : '登录失败，请稍后重试';
    form.password = '';
    passwordInput.value?.focus();
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <div class="signin">
    <div class="signin__panel">
      <aside class="intro">
        <router-link class="intro__back" to="/login">← 返回身份选择</router-link>
        <p class="intro__brand">知行课堂</p>
        <h1 class="intro__title">{{ door.label }}登录</h1>
        <p class="intro__desc">{{ door.scene }}</p>
        <ul class="intro__points">
          <li>{{ door.tagline }}</li>
          <li>账号由教务统一发放，登录后只看到你负责的内容。</li>
          <li>每一步操作都会留痕：谁、在哪个班、哪一版、什么时候。</li>
        </ul>
        <p class="intro__foot">知行课堂 · 教学与项目实训平台</p>
      </aside>

      <section class="form-panel">
        <header class="form-head">
          <p class="form-kicker">{{ door.short }}</p>
          <h2>{{ door.accountLabel }}</h2>
          <p class="form-desc">请使用{{ door.short }}账号登录</p>
        </header>

        <p v-if="errorMessage" class="banner banner--error" role="alert">{{ errorMessage }}</p>

        <form class="paper-form" @submit.prevent="submit">
          <label class="field">
            <span class="field__label">{{ door.accountLabel }}</span>
            <input
              ref="accountInput"
              v-model="form.username"
              placeholder="请输入账号"
              autocomplete="username"
              :disabled="submitting"
              :aria-invalid="Boolean(fieldErrors.username)"
              :aria-describedby="fieldErrors.username ? 'login-account-error' : undefined"
              @input="clearFieldError('username')"
            />
            <span v-if="fieldErrors.username" id="login-account-error" class="field__error" role="alert">
              {{ fieldErrors.username }}
            </span>
          </label>
          <label class="field">
            <span class="field__label">密码</span>
            <span class="password">
              <input
                ref="passwordInput"
                v-model="form.password"
                :type="showPassword ? 'text' : 'password'"
                placeholder="请输入密码"
                autocomplete="current-password"
                :disabled="submitting"
                :aria-invalid="Boolean(fieldErrors.password)"
                :aria-describedby="fieldErrors.password ? 'login-password-error' : undefined"
                @input="clearFieldError('password')"
              />
              <button
                type="button"
                class="password__toggle"
                :aria-pressed="showPassword"
                :aria-label="showPassword ? '隐藏密码' : '显示密码'"
                @click="showPassword = !showPassword"
              >
                {{ showPassword ? '隐藏' : '显示' }}
              </button>
            </span>
            <span v-if="fieldErrors.password" id="login-password-error" class="field__error" role="alert">
              {{ fieldErrors.password }}
            </span>
          </label>

          <button type="submit" class="btn btn--primary signin__submit" :disabled="submitting">
            {{ submitting ? '登录中…' : door.action }}
          </button>
        </form>

        <div v-if="demoAccounts.length" class="demo">
          <p class="demo__hint">演示账号（密码 {{ demoPassword }}）</p>
          <div class="demo__grid">
            <button
              v-for="account in demoAccounts"
              :key="account.username"
              type="button"
              class="demo__item"
              :class="{ 'is-active': form.username === account.username }"
              :data-test="`demo-account-${account.username}`"
              @click="fillDemo(account)"
            >
              <span>{{ account.role }}</span>
              <code>{{ account.username }}</code>
            </button>
          </div>
        </div>

        <div class="form-foot">
          <button type="button" class="link-btn" @click="toggleTheme">{{ night ? '切换宣纸主题' : '切换夜读主题' }}</button>
          <span>忘记密码请联系管理员重置</span>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.signin {
  display: grid;
  min-height: 100vh;
  padding: clamp(16px, 4vw, 48px);
  place-items: center;
  background:
    radial-gradient(1100px 520px at 12% -6%, color-mix(in srgb, var(--zx-tint) 56%, transparent) 0%, transparent 62%),
    radial-gradient(860px 480px at 102% 108%, color-mix(in srgb, var(--zx-tint) 40%, transparent) 0%, transparent 60%),
    var(--zx-bg);
  color: var(--zx-ink);
}

.signin__panel {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(340px, 420px);
  width: min(1040px, 100%);
  overflow: hidden;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-card);
  background: var(--zx-paper);
  box-shadow: var(--zx-shadow-float);
}

.intro {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: clamp(24px, 3.4vw, 42px);
  background: linear-gradient(168deg, var(--zx-tint) 0%, var(--zx-paper) 82%);
  border-right: 1px solid var(--zx-line);
}

.intro__back {
  align-self: flex-start;
  color: var(--zx-soft);
  font-size: 13px;
  text-decoration: none;
}

.intro__back:hover {
  color: var(--zx-brand);
}

.intro__brand {
  margin: 0;
  color: var(--zx-brand);
  font-family: var(--zx-serif);
  font-size: 14px;
  letter-spacing: 0.22em;
}

.intro__title {
  margin: 0;
  font-family: var(--zx-serif);
  font-size: clamp(26px, 3vw, 34px);
  font-weight: 600;
  letter-spacing: 0.06em;
}

.intro__desc {
  margin: 0;
  color: var(--zx-soft);
  font-family: var(--zx-serif);
  font-size: 15px;
  line-height: 1.9;
}

.intro__points {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin: 8px 0 0;
  padding: 0;
  color: var(--zx-soft);
  font-size: 13px;
  line-height: 1.7;
  list-style: none;
}

.intro__points li {
  padding-left: 18px;
  position: relative;
}

.intro__points li::before {
  content: '';
  position: absolute;
  top: 0.72em;
  left: 0;
  width: 9px;
  height: 1px;
  background: var(--zx-brand);
  opacity: 0.7;
}

.intro__foot {
  margin: auto 0 0;
  color: var(--zx-soft);
  font-size: 12px;
  letter-spacing: 0.08em;
}

.form-panel {
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: clamp(24px, 3.2vw, 40px);
}

.form-head {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.form-kicker {
  margin: 0;
  color: var(--zx-brand);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.16em;
}

.form-head h2 {
  margin: 0;
  font-family: var(--zx-serif);
  font-size: 24px;
  font-weight: 600;
}

.form-desc {
  margin: 0;
  color: var(--zx-soft);
  font-size: 13px;
}

.paper-form {
  gap: 16px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.field input {
  height: 46px;
  padding: 0 14px;
  border: 1px solid var(--zx-line-strong);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-ink);
  font: inherit;
  font-size: 15px;
}

.field input:focus {
  border-color: var(--zx-brand);
  outline: none;
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--zx-brand) 14%, transparent);
}

.field input[aria-invalid='true'] {
  border-color: var(--zx-danger);
}

.field__error {
  color: var(--zx-danger);
  font-size: 12px;
}

.password {
  position: relative;
  display: block;
}

.password input {
  width: 100%;
  padding-right: 62px;
}

.password__toggle {
  position: absolute;
  top: 50%;
  right: 8px;
  padding: 4px 8px;
  border: 0;
  border-radius: var(--zx-radius-control);
  background: transparent;
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  transform: translateY(-50%);
  cursor: pointer;
}

.password__toggle:hover {
  background: var(--zx-tint);
  color: var(--zx-brand);
}

.signin__submit {
  height: 46px;
  margin-top: 4px;
  font-size: 15px;
  letter-spacing: 0.12em;
}

.demo {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding-top: 14px;
  border-top: 1px dashed var(--zx-line);
}

.demo__hint {
  margin: 0;
  color: var(--zx-soft);
  font-size: 12px;
}

.demo__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.demo__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 12px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  text-align: left;
  cursor: pointer;
}

.demo__item:hover,
.demo__item.is-active {
  border-color: var(--zx-brand);
  color: var(--zx-brand);
}

.demo__item code {
  color: var(--zx-ink);
  font-family: var(--zx-font);
  font-weight: 600;
}

.form-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: auto;
  padding-top: 12px;
  border-top: 1px dashed var(--zx-line);
  color: var(--zx-soft);
  font-size: 11px;
}

.link-btn {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--zx-brand);
  font: inherit;
  font-size: 11px;
  cursor: pointer;
}

@media (max-width: 900px) {
  .signin__panel {
    grid-template-columns: 1fr;
  }

  .intro {
    border-right: 0;
    border-bottom: 1px solid var(--zx-line);
  }

  .intro__foot {
    display: none;
  }
}

@media (max-width: 560px) {
  .signin {
    padding: 0;
    place-items: stretch;
  }

  .signin__panel {
    min-height: 100vh;
    border: 0;
    border-radius: 0;
    box-shadow: none;
  }

  .intro {
    padding: 20px 18px 18px;
  }

  .intro__points {
    display: none;
  }

  .form-panel {
    padding: 20px 18px 28px;
  }

  .demo__grid {
    grid-template-columns: 1fr;
  }
}
</style>
