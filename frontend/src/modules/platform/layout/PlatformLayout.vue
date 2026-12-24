<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { SESSION_EXPIRED_EVENT } from '@/api/http';
import { useAuthStore } from '../stores/auth';

const ROLE_LABELS: Record<string, string> = {
  ADMIN: '系统管理员',
  TEACHER: '教师',
  STUDENT: '学生',
};

const auth = useAuthStore();
const route = useRoute();
const router = useRouter();

const menus = computed(() => (auth.user?.menus ?? []).filter((menu) => menu.path !== null));
const roleOptions = computed(() => auth.user?.roles ?? []);
const activeRoleName = computed(() => roleLabel(auth.user?.activeRole ?? ''));
const switchingRole = ref(false);

function roleLabel(code: string): string {
  return ROLE_LABELS[code] ?? code;
}

async function handleRoleChange(value: string | number | boolean): Promise<void> {
  const roleCode = String(value);
  if (!roleCode || roleCode === auth.user?.activeRole) {
    return;
  }
  switchingRole.value = true;
  try {
    await auth.switchRole(roleCode);
    await router.replace('/');
  } finally {
    switchingRole.value = false;
  }
}

function goMenu(path: string | null): void {
  if (path && path !== route.path) {
    void router.push(path);
  }
}

async function logout(): Promise<void> {
  await auth.logout();
  await router.replace('/login');
}

function handleSessionExpired(): void {
  auth.reset();
  void router.replace({ name: 'platform-login', query: { redirect: route.fullPath } });
}

onMounted(() => window.addEventListener(SESSION_EXPIRED_EVENT, handleSessionExpired));
onBeforeUnmount(() => window.removeEventListener(SESSION_EXPIRED_EVENT, handleSessionExpired));
</script>

<template>
  <div class="platform-layout">
    <aside class="platform-nav">
      <div class="nav-brand">知行课堂</div>
      <nav class="nav-list" aria-label="主菜单">
        <button
          v-for="menu in menus"
          :key="menu.id"
          type="button"
          class="nav-item"
          :class="{ active: route.path === menu.path }"
          @click="goMenu(menu.path)"
        >
          {{ menu.name }}
        </button>
        <p v-if="menus.length === 0" class="nav-empty">当前身份暂无可用菜单</p>
      </nav>
    </aside>

    <section class="platform-body">
      <header class="platform-header">
        <div class="user-info">
          <span class="user-name">{{ auth.user?.displayName }}</span>
          <el-select
            v-if="roleOptions.length > 1"
            class="role-switch"
            size="small"
            :model-value="auth.user?.activeRole ?? ''"
            :loading="switchingRole"
            @change="handleRoleChange"
          >
            <el-option v-for="code in roleOptions" :key="code" :label="roleLabel(code)" :value="code" />
          </el-select>
          <span v-else class="user-roles">{{ activeRoleName }}</span>
        </div>
        <el-button size="small" @click="logout">退出登录</el-button>
      </header>
      <main class="platform-main">
        <router-view />
      </main>
    </section>
  </div>
</template>

<style scoped>
.platform-layout {
  display: flex;
  min-height: 100%;
  background: var(--zx-bg);
}

.platform-nav {
  display: flex;
  flex-direction: column;
  width: 220px;
  flex-shrink: 0;
  background: var(--zx-nav);
  color: #ffffff;
}

.nav-brand {
  height: 56px;
  padding: 0 20px;
  font-size: 18px;
  font-weight: 600;
  line-height: 56px;
}

.nav-list {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px 10px;
}

.nav-item {
  padding: 10px 12px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #c9d6f2;
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.nav-item:hover {
  background: rgb(255 255 255 / 10%);
  color: #ffffff;
}

.nav-item.active {
  background: var(--zx-brand);
  color: #ffffff;
}

.nav-empty {
  margin: 8px 4px;
  font-size: 12px;
  color: #a3b3d6;
}

.platform-body {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.platform-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 56px;
  padding: 0 24px;
  border-bottom: 1px solid var(--zx-line);
  background: var(--zx-paper);
}

.user-info {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.user-name {
  font-weight: 600;
}

.user-roles {
  font-size: 12px;
  color: var(--zx-soft);
}

.platform-main {
  flex: 1;
  padding: 24px;
  overflow: auto;
}
</style>
