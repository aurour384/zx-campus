<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '../stores/auth';
import { resolveRedirectTarget } from '../utils/redirect';
import { doorOf, rememberLastDoor } from '../utils/roleMeta';
import { applyRole, applyTheme, readStoredTheme, saveTheme, type RoleCode, type ZxTheme } from '../utils/theme';
import ZxScene from '../components/ZxScene.vue';

const props = defineProps<{ role: RoleCode }>();

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();

const door = computed(() => doorOf(props.role));
const theme = ref<ZxTheme>(readStoredTheme());
const night = computed(() => theme.value === 'night');
const isAdminDoor = computed(() => props.role === 'ADMIN');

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
  <div class="signin" :style="{ '--door-accent': night ? door.accentNight : door.accent, '--door-tint': night ? door.tintNight : door.tint }">
    <div class="signin__wash" aria-hidden="true"></div>

    <div class="signin__top">
      <router-link class="back" to="/login">
        <svg class="back__arrow" viewBox="0 0 16 16" aria-hidden="true">
          <path d="M9.5 3.5 5 8l4.5 4.5" />
        </svg>
        返回身份选择
      </router-link>
      <span class="signin__brand">
        <i class="signin__seal" aria-hidden="true">知行</i>
        知行课堂
      </span>
      <button
        type="button"
        class="theme-toggle"
        :aria-label="night ? '切换到宣纸主题' : '切换到夜读主题'"
        @click="toggleTheme"
      >
        <svg v-if="night" viewBox="0 0 16 16" aria-hidden="true">
          <circle cx="8" cy="8" r="3" />
          <path d="M8 1.4v1.6M8 13v1.6M1.4 8H3M13 8h1.6M3.3 3.3l1.1 1.1M11.6 11.6l1.1 1.1M12.7 3.3l-1.1 1.1M4.4 11.6l-1.1 1.1" />
        </svg>
        <svg v-else viewBox="0 0 16 16" aria-hidden="true">
          <path d="M12.9 10.7a5.6 5.6 0 0 1-7.6-7.6 5.9 5.9 0 1 0 7.6 7.6Z" />
        </svg>
        <span>{{ night ? '宣纸' : '夜读' }}</span>
      </button>
    </div>

    <div class="signin__shell">
      <aside class="art" :class="{ 'art--dark': isAdminDoor }" aria-hidden="true">
        <p class="art__scene"><span class="art__scene-line"></span>{{ door.scene }}</p>
        <div class="art__stage">
          <span class="art__halo"></span>
          <div class="art__canvas">
            <ZxScene :kind="door.art" />
          </div>
        </div>
        <p class="art__verse">{{ door.tagline }}</p>
        <span class="art__seal">{{ door.short }}</span>
      </aside>

      <section class="form-panel">
        <header class="form-head">
          <p class="form-kicker"><span class="form-kicker__line"></span>知行课堂 · {{ door.short }}</p>
          <h1>{{ door.label }}登录</h1>
          <p class="form-desc">请使用{{ door.short }}账号登录</p>
        </header>

        <p v-if="errorMessage" class="banner banner--error" role="alert">{{ errorMessage }}</p>

        <form class="paper-form" @submit.prevent="submit">
          <label class="field">
            <span class="field__label">{{ door.accountLabel }}</span>
            <span class="control">
              <svg class="control__icon" viewBox="0 0 20 20" aria-hidden="true">
                <circle cx="10" cy="7" r="3.1" />
                <path d="M4.6 16c.8-2.8 3-4.5 5.4-4.5s4.6 1.7 5.4 4.5" />
              </svg>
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
            </span>
            <span v-if="fieldErrors.username" id="login-account-error" class="field__error" role="alert">
              {{ fieldErrors.username }}
            </span>
          </label>
          <label class="field">
            <span class="field__label">密码</span>
            <span class="control">
              <svg class="control__icon" viewBox="0 0 20 20" aria-hidden="true">
                <rect x="4.6" y="9" width="10.8" height="7.4" rx="1.6" />
                <path d="M7.2 9V7.1a2.8 2.8 0 0 1 5.6 0V9" />
              </svg>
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
                <svg v-if="showPassword" viewBox="0 0 20 20" aria-hidden="true">
                  <path d="M3 10c1.8-3.1 4.2-4.6 7-4.6s5.2 1.5 7 4.6c-1.8 3.1-4.2 4.6-7 4.6S4.8 13.1 3 10Z" />
                  <circle cx="10" cy="10" r="2.2" />
                  <path d="m4.4 15.6 11.2-11.2" />
                </svg>
                <svg v-else viewBox="0 0 20 20" aria-hidden="true">
                  <path d="M3 10c1.8-3.1 4.2-4.6 7-4.6s5.2 1.5 7 4.6c-1.8 3.1-4.2 4.6-7 4.6S4.8 13.1 3 10Z" />
                  <circle cx="10" cy="10" r="2.2" />
                </svg>
              </button>
            </span>
            <span v-if="fieldErrors.password" id="login-password-error" class="field__error" role="alert">
              {{ fieldErrors.password }}
            </span>
          </label>

          <button type="submit" class="btn btn--primary signin__submit" :disabled="submitting">
            <span>{{ submitting ? '登录中…' : door.action }}</span>
            <svg class="signin__submit-arrow" viewBox="0 0 16 16" aria-hidden="true">
              <path d="M2.6 8h10.2M9 4.2 12.8 8 9 11.8" />
            </svg>
          </button>
        </form>

        <details v-if="demoAccounts.length" class="demo">
          <summary>演示账号（密码 {{ demoPassword }}）</summary>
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
        </details>

        <p class="signin__foot">
          凭据由教务统一发放；忘记密码请联系管理员重置。仅演示模式展示样例账号。
        </p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.signin {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  padding: 20px clamp(16px, 4vw, 40px) 26px;
  overflow: hidden;
  background:
    radial-gradient(900px 460px at 10% 4%, color-mix(in srgb, var(--zx-tint) 72%, transparent) 0%, transparent 62%),
    radial-gradient(760px 420px at 96% 98%, color-mix(in srgb, var(--zx-tint) 52%, transparent) 0%, transparent 66%),
    var(--zx-bg);
  color: var(--zx-ink);
}

/* 纸纤维底纹：四周淡出，不干扰表单阅读 */
.signin__wash {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image: repeating-linear-gradient(0deg, var(--zx-line) 0 1px, transparent 1px 4px);
  opacity: 0.14;
  mask-image: radial-gradient(90% 78% at 50% 50%, #000 20%, transparent 86%);
}

.signin__top {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  width: min(1080px, 100%);
  min-height: 36px;
  margin: 0 auto;
}

.back {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  justify-self: start;
  margin-left: -6px;
  padding: 5px 10px 5px 6px;
  border-radius: 999px;
  color: var(--zx-soft);
  font-size: 13px;
  text-decoration: none;
  transition:
    color 0.18s ease,
    background-color 0.18s ease;
}

.back__arrow {
  width: 14px;
  height: 14px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.back:hover {
  background: color-mix(in srgb, var(--door-tint) 66%, transparent);
  color: var(--door-accent);
}

.signin__brand {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  justify-self: center;
  color: var(--zx-soft);
  font-family: var(--zx-serif);
  font-size: 14px;
  letter-spacing: 0.22em;
}

.signin__seal {
  display: grid;
  width: 22px;
  height: 22px;
  place-items: center;
  border: 1px solid var(--zx-annotation);
  border-radius: 2px;
  color: var(--zx-annotation);
  font-family: var(--zx-serif);
  font-style: normal;
  font-size: 9px;
  line-height: 1.05;
  letter-spacing: 0;
  writing-mode: vertical-rl;
}

.theme-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  justify-self: end;
  height: 30px;
  padding: 0 12px;
  border: 1px solid var(--zx-line-strong);
  border-radius: 999px;
  background: color-mix(in srgb, var(--zx-paper) 72%, transparent);
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  transition:
    border-color 0.18s ease,
    color 0.18s ease,
    background-color 0.18s ease;
}

.theme-toggle svg {
  width: 14px;
  height: 14px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.35;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.theme-toggle:hover {
  border-color: var(--door-accent);
  background: var(--zx-paper);
  color: var(--door-accent);
}

.signin__shell {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: 54fr 46fr;
  width: min(1080px, 100%);
  min-height: min(612px, calc(100vh - 128px));
  margin: auto;
  overflow: hidden;
  border: 1px solid var(--zx-line);
  border-top: 3px solid var(--door-accent);
  border-radius: var(--zx-radius-card);
  background: var(--zx-paper);
  box-shadow: var(--zx-shadow-float);
  animation: signin-rise 0.5s ease both;
}

.art {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 30px 34px 28px;
  overflow: hidden;
  background:
    radial-gradient(120% 86% at 22% 0%, color-mix(in srgb, var(--door-tint) 90%, transparent) 0%, transparent 62%),
    linear-gradient(168deg, var(--door-tint) 0%, var(--zx-paper) 84%);
  border-right: 1px solid var(--zx-line);
}

/* 竖向暗纹，像立起来的纸帘 */
.art::after {
  content: '';
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image: repeating-linear-gradient(90deg, var(--zx-line) 0 1px, transparent 1px 7px);
  opacity: 0.14;
  mask-image: linear-gradient(180deg, #000 0%, transparent 64%);
}

.art--dark {
  background: linear-gradient(160deg, #22364f 0%, #1d3147 52%, #16263a 100%);
  border-right-color: transparent;
  color: #dfe8f4;
}

.art--dark::after {
  background-image: repeating-linear-gradient(90deg, #fff 0 1px, transparent 1px 7px);
  opacity: 0.06;
}

.art__scene {
  position: relative;
  z-index: 1;
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0;
  color: var(--zx-soft);
  font-family: var(--zx-serif);
  font-size: 13px;
  letter-spacing: 0.18em;
}

.art--dark .art__scene {
  color: #a9bad0;
}

.art__scene-line {
  width: 26px;
  height: 1px;
  background: currentColor;
  opacity: 0.5;
}

.art__stage {
  position: relative;
  z-index: 1;
  display: grid;
  flex: 1;
  place-items: center;
  padding: 10px 0;
}

/* 月洞窗：线稿居中，圆环只取端色的一点点 */
.art__halo {
  position: absolute;
  width: min(74%, 330px);
  aspect-ratio: 1;
  border: 1px solid color-mix(in srgb, var(--door-accent) 22%, transparent);
  border-radius: 50%;
  background: radial-gradient(circle at 50% 42%, color-mix(in srgb, var(--door-accent) 9%, transparent) 0%, transparent 68%);
  box-shadow: inset 0 0 0 8px color-mix(in srgb, var(--door-accent) 4%, transparent);
}

.art--dark .art__halo {
  border-color: rgb(255 255 255 / 15%);
  background: radial-gradient(circle at 50% 42%, rgb(255 255 255 / 8%) 0%, transparent 66%);
  box-shadow: inset 0 0 0 8px rgb(255 255 255 / 4%);
}

.art__canvas {
  position: relative;
  display: flex;
  align-items: center;
  width: min(70%, 300px);
  aspect-ratio: 2 / 1;
  color: var(--zx-ink);
  opacity: 0.82;
}

.art--dark .art__canvas {
  color: #e3eaf4;
  opacity: 0.9;
}

.art__seal {
  position: absolute;
  right: 30px;
  bottom: 26px;
  padding: 7px 5px;
  border: 1px solid currentColor;
  border-radius: 2px;
  color: color-mix(in srgb, var(--door-accent) 76%, var(--zx-ink));
  font-family: var(--zx-serif);
  font-size: 12px;
  letter-spacing: 0.2em;
  opacity: 0.62;
  writing-mode: vertical-rl;
}

.art--dark .art__seal {
  color: color-mix(in srgb, var(--door-accent) 78%, #fff);
}

.art__verse {
  position: relative;
  z-index: 1;
  margin: 0;
  color: var(--zx-soft);
  font-family: var(--zx-serif);
  font-size: 15px;
  letter-spacing: 0.18em;
}

.art--dark .art__verse {
  color: #c6d5e6;
}

.form-panel {
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: clamp(30px, 3.6vw, 46px) clamp(26px, 3.4vw, 44px);
}

.form-head {
  margin-bottom: 22px;
}

.form-kicker {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 10px;
  color: var(--door-accent);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.18em;
}

.form-kicker__line {
  width: 18px;
  height: 2px;
  border-radius: 2px;
  background: currentColor;
}

.form-head h1 {
  margin: 0 0 6px;
  font-family: var(--zx-serif);
  font-size: 28px;
  font-weight: 600;
  line-height: 38px;
  letter-spacing: 0.06em;
}

.form-desc {
  margin: 0;
  color: var(--zx-soft);
  font-size: 13px;
}

.paper-form {
  gap: 18px;
  width: min(380px, 100%);
}

.field__error {
  margin-left: 2px;
  color: var(--zx-danger);
  font-size: 12px;
  line-height: 18px;
}

.control {
  position: relative;
  display: block;
}

.control__icon {
  position: absolute;
  top: 50%;
  left: 13px;
  width: 17px;
  height: 17px;
  transform: translateY(-50%);
  color: var(--zx-soft);
  fill: none;
  stroke: currentColor;
  stroke-width: 1.45;
  stroke-linecap: round;
  stroke-linejoin: round;
  pointer-events: none;
  transition: color 0.18s ease;
}

.paper-form input {
  height: 46px;
  padding-left: 38px;
  border-color: var(--zx-line-strong);
  background: var(--zx-bg);
  transition:
    border-color 0.18s ease,
    box-shadow 0.18s ease,
    background-color 0.18s ease;
}

.paper-form input::placeholder {
  color: color-mix(in srgb, var(--zx-soft) 62%, transparent);
}

.paper-form input:focus {
  border-color: var(--door-accent);
  outline: none;
  background: var(--zx-paper);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--door-accent) 14%, transparent);
}

.paper-form input[aria-invalid='true'] {
  border-color: var(--zx-danger);
}

.paper-form input[aria-invalid='true']:focus {
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--zx-danger) 14%, transparent);
}

.control:focus-within .control__icon {
  color: var(--door-accent);
}

.control:has(input[aria-invalid='true']) .control__icon {
  color: var(--zx-danger);
}

.control:has(input:disabled) {
  opacity: 0.7;
}

.control input {
  width: 100%;
}

.control:has(.password__toggle) input {
  padding-right: 48px;
}

.password__toggle {
  position: absolute;
  top: 50%;
  right: 7px;
  display: inline-flex;
  width: 32px;
  height: 32px;
  align-items: center;
  justify-content: center;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--zx-soft);
  cursor: pointer;
  transform: translateY(-50%);
  transition:
    color 0.18s ease,
    background-color 0.18s ease;
}

.password__toggle svg {
  width: 17px;
  height: 17px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.4;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.password__toggle:hover {
  background: var(--door-tint);
  color: var(--door-accent);
}

.signin__submit {
  height: 46px;
  margin-top: 6px;
  gap: 8px;
  border: 1px solid var(--door-accent);
  background: linear-gradient(180deg, color-mix(in srgb, var(--door-accent) 90%, #fff) 0%, var(--door-accent) 100%);
  color: var(--zx-brand-ink);
  font-size: 15px;
  letter-spacing: 0.14em;
  box-shadow: 0 8px 18px color-mix(in srgb, var(--door-accent) 20%, transparent);
  transition:
    transform 0.16s ease,
    box-shadow 0.16s ease,
    filter 0.16s ease;
}

.signin__submit:hover:not(:disabled) {
  background: linear-gradient(180deg, color-mix(in srgb, var(--door-accent) 90%, #fff) 0%, var(--door-accent) 100%);
  filter: brightness(1.05);
  box-shadow: 0 12px 24px color-mix(in srgb, var(--door-accent) 26%, transparent);
}

.signin__submit:active:not(:disabled) {
  box-shadow: 0 4px 10px color-mix(in srgb, var(--door-accent) 18%, transparent);
  transform: translateY(1px);
}

.signin__submit-arrow {
  width: 15px;
  height: 15px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
  transition: transform 0.18s ease;
}

.signin__submit:hover:not(:disabled) .signin__submit-arrow {
  transform: translateX(3px);
}

.demo {
  width: min(380px, 100%);
  margin-top: 16px;
  border: 1px dashed var(--zx-line-strong);
  border-radius: var(--zx-radius-card);
  background: color-mix(in srgb, var(--zx-tint) 32%, transparent);
  color: var(--zx-soft);
  font-size: 12px;
}

.demo summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  cursor: pointer;
  list-style: none;
}

.demo summary::-webkit-details-marker {
  display: none;
}

.demo summary::after {
  content: '';
  width: 6px;
  height: 6px;
  border-right: 1.5px solid currentColor;
  border-bottom: 1.5px solid currentColor;
  transform: rotate(45deg) translateY(-2px);
  transition: transform 0.18s ease;
}

.demo[open] summary::after {
  transform: rotate(-135deg) translateY(-2px);
}

.demo__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  padding: 0 12px 12px;
}

.demo__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 10px;
  border: 1px solid var(--zx-line);
  border-radius: 6px;
  background: var(--zx-paper);
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  text-align: left;
  cursor: pointer;
  transition:
    border-color 0.16s ease,
    box-shadow 0.16s ease,
    color 0.16s ease;
}

.demo__item:hover,
.demo__item.is-active {
  border-color: var(--door-accent);
  box-shadow: inset 0 0 0 1px var(--door-accent);
  color: var(--door-accent);
}

.demo__item code {
  color: var(--zx-ink);
  font-family: var(--zx-font);
  font-weight: 600;
}

.signin__foot {
  width: min(380px, 100%);
  margin: 22px 0 0;
  padding-top: 16px;
  border-top: 1px dashed var(--zx-line);
  color: var(--zx-soft);
  font-size: 11px;
  line-height: 1.7;
}

@keyframes signin-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@media (max-width: 1023px) {
  .signin__shell {
    grid-template-columns: 1fr;
    min-height: 0;
  }

  .art {
    max-height: 212px;
    padding: 20px 24px 16px;
    border-right: 0;
    border-bottom: 1px solid var(--zx-line);
  }

  .art__stage {
    padding: 6px 0;
  }

  /* 窄屏改为横向短幅，避免圆形装饰压到题记 */
  .art__halo {
    display: none;
  }

  .art__canvas {
    width: min(30%, 170px);
  }

  .art__seal {
    right: 18px;
    bottom: 14px;
  }

  .art__verse {
    font-size: 14px;
  }

  .form-panel {
    justify-content: flex-start;
    padding: 26px 24px;
  }

  .paper-form,
  .demo,
  .signin__foot {
    width: min(520px, 100%);
  }
}

@media (max-width: 767px) {
  .signin {
    padding: 14px 16px 22px;
  }

  .signin__top {
    min-height: 32px;
  }

  .signin__brand {
    font-size: 13px;
    letter-spacing: 0.16em;
  }

  .art {
    max-height: 104px;
    padding: 14px 18px 12px;
  }

  .art__stage,
  .art__seal {
    display: none;
  }

  .art__verse {
    margin-top: auto;
    font-size: 13px;
    letter-spacing: 0.14em;
  }

  .form-panel {
    padding: 22px 18px 24px;
  }

  .form-head {
    margin-bottom: 18px;
  }

  .form-head h1 {
    font-size: 22px;
    line-height: 32px;
  }

  .paper-form {
    gap: 16px;
  }

  .signin__foot {
    margin-top: 18px;
  }
}
</style>
