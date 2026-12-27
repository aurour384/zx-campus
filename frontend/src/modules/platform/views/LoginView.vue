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
    <section class="login-card">
      <h1 class="login-title">知行课堂</h1>
      <p class="login-desc">教学与项目实训管理平台 · 从备课到反馈，一路可追</p>

      <div v-if="errorMessage" class="banner banner--error" role="alert">{{ errorMessage }}</div>

      <div v-if="demoAccounts.length" class="demo-accounts">
        <p class="demo-title">演示账号（点击填入，密码统一 {{ demoPassword }}）</p>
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

      <form class="paper-form" @submit.prevent="submit">
        <label class="field">
          <span class="field__label">账号</span>
          <input v-model="form.username" placeholder="请输入账号" autocomplete="username" :disabled="submitting" />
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
</template>

<style scoped>
.login-page {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 100%;
  padding: 24px;
  background: var(--zx-bg);
}

.login-card {
  width: min(420px, 100%);
  padding: 36px 32px 28px;
  border: 1px solid var(--zx-line);
  border-top: 3px solid var(--zx-brand);
  border-radius: 4px;
  background: var(--zx-paper);
  box-shadow: 0 12px 32px rgb(32 78 120 / 12%);
}

.login-title {
  margin: 0 0 6px;
  color: var(--zx-ink);
  font-family: var(--zx-serif);
  font-size: 30px;
  font-weight: 600;
  line-height: 42px;
}

.login-desc {
  margin: 0 0 24px;
  color: var(--zx-soft);
  font-size: 13px;
}

.login-submit {
  width: 100%;
}

.demo-accounts {
  margin: 0 0 18px;
  padding: 12px;
  border: 1px dashed var(--zx-line);
  background: var(--zx-tint);
}

.demo-title {
  margin: 0 0 8px;
  font-size: 12px;
  color: var(--zx-soft);
}

.demo-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px;
}

.demo-account {
  display: flex;
  flex-direction: column;
  gap: 2px;
  align-items: flex-start;
  padding: 6px 8px;
  border: 1px solid var(--zx-line);
  border-radius: 3px;
  background: var(--zx-paper);
  cursor: pointer;
  text-align: left;
}

.demo-account:hover,
.demo-account--active {
  border-color: var(--zx-brand);
  background: var(--zx-paper);
  box-shadow: inset 0 0 0 1px var(--zx-brand);
}

.demo-role {
  font-size: 11px;
  color: var(--zx-soft);
}

.demo-account code {
  color: var(--zx-ink);
  font-size: 12px;
}

.login-hint {
  margin: 20px 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--zx-soft);
}
</style>
