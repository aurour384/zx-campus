<script setup lang="ts">
import { reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '../stores/auth';
import { resolveRedirectTarget } from '../utils/redirect';

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();
// 演示账号只在开发构建或显式开启演示开关时出现，生产环境不保留账号提示。
const demoPassword = 'Zx@12345';
const demoAccounts =
  import.meta.env.DEV || import.meta.env.VITE_SHOW_DEMO_ACCOUNTS === 'true'
    ? [
        { role: '管理员', username: 'admin' },
        { role: '教师', username: 'teacher' },
        { role: '教师 2', username: 'teacher2' },
        { role: '学生', username: 'student' },
        { role: '学生 2', username: 'student2' },
      ]
    : [];

const form = reactive({ username: '', password: '' });
const submitting = ref(false);
const errorMessage = ref('');

function fillDemo(account: { role: string; username: string }): void {
  form.username = account.username;
  form.password = demoPassword;
  errorMessage.value = '';
}

async function submit(): Promise<void> {
  if (submitting.value) {
    return;
  }
  submitting.value = true;
  errorMessage.value = '';
  try {
    await auth.login({ username: form.username.trim(), password: form.password });
    await router.replace(resolveRedirectTarget(route.query.redirect));
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '登录失败，请稍后重试';
  } finally {
    submitting.value = false;
  }
}
</script>

<template>
  <div class="login-page">
    <div class="login-shell">
      <aside class="brand-panel" aria-hidden="true">
        <div class="brand-top">
          <span class="brand-mark">知</span>
          <span class="brand-eyebrow">ZX CAMPUS · 教学实训平台</span>
        </div>

        <div class="brand-copy">
          <h1>知行课堂</h1>
          <p>从备课、授课到作业与成长履历，<br />把每一次教学留在同一条线上。</p>
        </div>

        <ul class="brand-points">
          <li><span>01</span>备课、排课与授课记录</li>
          <li><span>02</span>作业发布、提交与退回补交</li>
          <li><span>03</span>成长履历与教学改进闭环</li>
        </ul>

        <p class="brand-foot">2026 · 首批功能演示</p>
      </aside>

      <section class="login-card">
        <header class="login-head">
          <p class="login-kicker">Welcome back</p>
          <h2>登录知行课堂</h2>
          <p class="login-desc">使用教师、学生或管理员账号进入平台</p>
        </header>

        <div v-if="errorMessage" class="banner banner--error" role="alert">{{ errorMessage }}</div>

        <div v-if="demoAccounts.length" class="demo-accounts">
          <div class="demo-head">
            <p class="demo-title">演示账号</p>
            <span class="demo-pass">密码 {{ demoPassword }}</span>
          </div>
          <div class="demo-grid">
            <button
              v-for="account in demoAccounts"
              :key="account.username"
              type="button"
              class="demo-account"
              :class="{ 'demo-account--active': form.username === account.username }"
              :data-test="`demo-account-${account.username}`"
              @click="fillDemo(account)"
            >
              <span class="demo-role">{{ account.role }}</span>
              <code>{{ account.username }}</code>
            </button>
          </div>
        </div>

        <form class="login-form" @submit.prevent="submit">
          <label class="field">
            <span class="field__label">账号</span>
            <input
              v-model="form.username"
              placeholder="请输入账号"
              autocomplete="username"
              :disabled="submitting"
            />
          </label>
          <label class="field">
            <span class="field__label">密码</span>
            <input
              v-model="form.password"
              type="password"
              placeholder="请输入密码"
              autocomplete="current-password"
              :disabled="submitting"
              @keyup.enter="submit"
            />
          </label>
          <button type="submit" class="btn btn--primary login-submit" :disabled="submitting">
            {{ submitting ? '登录中…' : '登录' }}
          </button>
        </form>

        <p v-if="demoAccounts.length" class="login-hint">
          样例账号仅由 dev profile 创建，仅用于联调；也可手动输入其他账号。
        </p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.login-page {
  display: grid;
  place-items: center;
  min-height: 100%;
  padding: clamp(16px, 4vw, 48px);
  background:
    radial-gradient(900px 520px at 10% 8%, #edf4fb 0%, transparent 62%),
    radial-gradient(720px 460px at 92% 94%, #f3eddf 0%, transparent 66%),
    var(--zx-bg);
}

.login-shell {
  display: grid;
  grid-template-columns: 1.06fr 0.94fr;
  width: min(980px, 100%);
  min-height: min(620px, calc(100vh - 48px));
  overflow: hidden;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
  box-shadow: 0 24px 70px rgb(21 44 70 / 16%);
}

.brand-panel {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: clamp(32px, 4vw, 48px) clamp(28px, 4vw, 46px) 34px;
  overflow: hidden;
  color: #ffffff;
  background: linear-gradient(152deg, #1a3858 0%, #152c46 58%, #102238 100%);
}

.brand-panel::before,
.brand-panel::after {
  position: absolute;
  border: 1px solid rgb(255 255 255 / 9%);
  border-radius: 50%;
  content: '';
  pointer-events: none;
}

.brand-panel::before {
  top: -110px;
  right: -120px;
  width: 340px;
  height: 340px;
}

.brand-panel::after {
  right: -60px;
  bottom: -120px;
  width: 240px;
  height: 240px;
}

.brand-top {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 12px;
  align-items: center;
}

.brand-mark {
  display: grid;
  width: 42px;
  height: 42px;
  place-items: center;
  border: 1px solid rgb(255 255 255 / 38%);
  background: rgb(255 255 255 / 6%);
  color: #ffffff;
  font-family: var(--zx-serif);
  font-size: 21px;
}

.brand-eyebrow {
  color: #a9c0da;
  font-size: 11px;
  letter-spacing: 0.14em;
}

.brand-copy {
  position: relative;
  z-index: 1;
  margin-top: clamp(52px, 8vh, 86px);
}

.brand-copy h1 {
  margin: 0 0 18px;
  color: #ffffff;
  font-family: var(--zx-serif);
  font-size: clamp(34px, 4vw, 50px);
  font-weight: 600;
  letter-spacing: 0.12em;
  line-height: 1.2;
}

.brand-copy p {
  margin: 0;
  color: #c5d4e6;
  font-size: 14px;
  line-height: 1.95;
}

.brand-points {
  position: relative;
  z-index: 1;
  display: grid;
  gap: 0;
  margin: auto 0 0;
  padding: 0;
  list-style: none;
}

.brand-points li {
  display: flex;
  gap: 12px;
  align-items: baseline;
  padding: 11px 0;
  border-top: 1px solid rgb(255 255 255 / 11%);
  color: #d8e2ee;
  font-size: 13px;
}

.brand-points span {
  color: #86a8cc;
  font-family: var(--zx-serif);
  font-size: 11px;
  letter-spacing: 0.08em;
}

.brand-foot {
  position: relative;
  z-index: 1;
  margin: 26px 0 0;
  color: #7f97b5;
  font-size: 10px;
  letter-spacing: 0.18em;
}

.login-card {
  display: flex;
  flex-direction: column;
  padding: clamp(28px, 4vw, 44px);
  background: linear-gradient(180deg, #ffffff 0%, #fdfcf9 100%);
}

.login-head {
  margin-bottom: 22px;
}

.login-kicker {
  margin: 0 0 6px;
  color: var(--zx-brand);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.2em;
  text-transform: uppercase;
}

.login-head h2 {
  margin: 0 0 6px;
  color: var(--zx-ink);
  font-family: var(--zx-serif);
  font-size: 26px;
  font-weight: 600;
  line-height: 1.4;
}

.login-desc {
  margin: 0;
  color: var(--zx-soft);
  font-size: 12px;
}

.demo-accounts {
  margin: 0 0 20px;
  padding: 12px;
  border: 1px dashed #cfdae6;
  border-radius: 4px;
  background: #f7fafc;
}

.demo-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.demo-title {
  margin: 0;
  color: var(--zx-ink);
  font-size: 12px;
  font-weight: 600;
}

.demo-pass {
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--zx-tint);
  color: var(--zx-brand);
  font-size: 10px;
}

.demo-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
}

.demo-account {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 9px;
  border: 1px solid var(--zx-line);
  border-radius: 3px;
  background: var(--zx-paper);
  cursor: pointer;
  text-align: left;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.demo-account:hover,
.demo-account--active {
  border-color: var(--zx-brand);
  box-shadow: inset 0 0 0 1px var(--zx-brand);
}

.demo-role {
  color: var(--zx-soft);
  font-size: 11px;
}

.demo-account code {
  color: var(--zx-ink);
  font-family: var(--zx-font);
  font-size: 12px;
  font-weight: 600;
}

.login-form {
  display: grid;
  gap: 13px;
}

.login-form .field {
  display: block;
}

.login-form .field__label {
  display: block;
  margin-bottom: 5px;
  color: var(--zx-soft);
  font-size: 11px;
}

.login-form input {
  width: 100%;
  height: 42px;
  padding: 0 12px;
  border: 1px solid var(--zx-line);
  border-radius: 3px;
  outline: none;
  background: #ffffff;
  color: var(--zx-ink);
  font: inherit;
  transition:
    border-color 0.15s ease,
    box-shadow 0.15s ease;
}

.login-form input:focus {
  border-color: var(--zx-brand);
  box-shadow: 0 0 0 3px rgb(32 78 120 / 11%);
}

.login-submit {
  width: 100%;
  height: 44px;
  margin-top: 3px;
  font-size: 14px;
  letter-spacing: 0.08em;
}

.login-hint {
  margin: 18px 0 0;
  padding-top: 14px;
  border-top: 1px dashed var(--zx-line);
  color: var(--zx-soft);
  font-size: 10px;
  line-height: 1.7;
}

@media (max-width: 760px) {
  .login-shell {
    grid-template-columns: 1fr;
    min-height: 0;
  }

  .brand-panel {
    padding: 24px 24px 22px;
  }

  .brand-copy {
    margin-top: 26px;
  }

  .brand-copy h1 {
    margin-bottom: 8px;
    font-size: 30px;
  }

  .brand-copy p,
  .brand-points,
  .brand-foot {
    display: none;
  }

  .login-card {
    padding: 26px 24px 24px;
  }
}
</style>
