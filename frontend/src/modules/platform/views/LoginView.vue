<script setup lang="ts">
import { reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '../stores/auth';
import { resolveRedirectTarget } from '../utils/redirect';

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();
// 样例账号与密码只在本地开发构建中出现，生产构建不保留该提示。
const demoHint = import.meta.env.DEV
  ? '演示账号：admin / teacher / teacher2 / student / student2，初始密码 Zx@12345。样例账号仅由 dev profile 创建，仅用于联调。'
  : '';

const form = reactive({ username: '', password: '' });
const submitting = ref(false);
const errorMessage = ref('');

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

      <p v-if="demoHint" class="login-hint">{{ demoHint }}</p>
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

.login-hint {
  margin: 20px 0 0;
  font-size: 12px;
  line-height: 18px;
  color: var(--zx-soft);
}
</style>
