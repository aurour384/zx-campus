<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { RouterView, useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '../stores/auth';
import { buildNavGroups, roleLabels } from '../utils/navGroups';
import { filterAccessibleMenus } from '../utils/menuSearch';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();
const searchQuery = ref('');
const expanded = ref<Record<string, boolean>>({});

const roleText = computed(() => roleLabels[auth.user?.activeRole ?? ''] ?? '未分配角色');
const navGroups = computed(() => buildNavGroups(auth.user?.activeRole, auth.user?.menus ?? []));
const currentPath = computed(() => route.path);

const visibleGroups = computed(() => {
  const query = searchQuery.value.trim();
  if (!query) {
    return navGroups.value;
  }
  return navGroups.value
    .map((group) => ({ ...group, items: filterAccessibleMenus(group.items, query) }))
    .filter((group) => group.items.length > 0);
});

function isCurrent(path: string | null): boolean {
  return Boolean(path) && path === currentPath.value;
}

watch(
  () => [navGroups.value, currentPath.value] as const,
  () => {
    for (const group of navGroups.value) {
      if (group.items.some((item) => item.path === currentPath.value)) {
        expanded.value[group.key] = true;
      } else if (!(group.key in expanded.value)) {
        // 首次出现且不包含当前路由的分组默认收起，侧栏保持紧凑；
        // 只有一个二级页的分组默认展开，方便看到唯一入口。
        expanded.value[group.key] = group.items.length === 1;
      }
    }
  },
  { immediate: true },
);

function toggleGroup(groupKey: string): void {
  expanded.value[groupKey] = !(expanded.value[groupKey] ?? true);
}

function openGroupOrItem(groupKey: string): void {
  const group = navGroups.value.find((item) => item.key === groupKey);
  if (!group) {
    return;
  }
  if (group.items.length === 1) {
    void router.push(group.items[0].path ?? '/');
    return;
  }
  toggleGroup(groupKey);
}

const hasMessages = computed(() => (auth.user?.menus ?? []).some((menu) => menu.code === 'platform.messages'));
const availableRoles = computed(() => auth.user?.roles ?? []);

function roleName(role: string): string {
  return roleLabels[role] ?? role;
}

async function switchRole(roleCode: string): Promise<void> {
  await auth.switchRole(roleCode);
  await router.replace('/');
}

async function logout(): Promise<void> {
  await auth.logout();
  await router.push('/login');
}
</script>

<template>
  <div class="layout">
    <aside class="sidebar">
      <div class="brand">
        <span class="brand-title">知行课堂</span>
        <span class="brand-sub">{{ roleText }}</span>
      </div>

      <nav class="nav">
        <router-link class="nav-item nav-today" :class="{ 'is-current': isCurrent('/') }" to="/">今日</router-link>
        <div v-for="group in visibleGroups" :key="group.key" class="nav-group">
          <button
            type="button"
            class="nav-item nav-group-title"
            :aria-expanded="expanded[group.key] !== false"
            @click="openGroupOrItem(group.key)"
          >
            <span>{{ group.label }}</span>
            <span class="nav-chevron">{{ expanded[group.key] === false ? '▸' : '▾' }}</span>
          </button>
          <div v-if="expanded[group.key] !== false" class="nav-items">
            <router-link
              v-for="item in group.items"
              :key="item.id"
              class="nav-item nav-sub"
              :class="{ 'is-current': isCurrent(item.path) }"
              :to="item.path ?? '/'"
            >
              {{ item.name }}
            </router-link>
          </div>
        </div>
      </nav>
    </aside>

    <div class="content">
      <header class="topbar">
        <label class="search">
          <span class="search-label">搜索</span>
          <input v-model="searchQuery" type="search" placeholder="按名称或功能编码筛选" />
        </label>

        <router-link v-if="hasMessages" class="message-link" to="/platform/messages">消息</router-link>

        <div v-if="availableRoles.length > 1" class="role-switch">
          <button
            v-for="role in availableRoles"
            :key="role"
            type="button"
            :class="{ 'is-active': role === auth.user?.activeRole }"
            @click="switchRole(role)"
          >
            {{ roleName(role) }}
          </button>
        </div>

        <div class="identity">
          <strong>{{ auth.user?.displayName }}</strong>
          <span>{{ roleText }}</span>
        </div>
        <button type="button" class="logout" @click="logout">退出</button>
      </header>

      <main class="main">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.layout {
  display: flex;
  min-height: 100vh;
  background: var(--zx-bg);
  color: var(--zx-ink);
}

.sidebar {
  display: flex;
  flex: 0 0 220px;
  flex-direction: column;
  background: var(--zx-nav);
  color: #e6edf4;
}

.brand {
  display: flex;
  flex-direction: column;
  padding: 20px 20px 16px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.12);
}

.brand-title {
  font-family: var(--zx-serif);
  font-size: 20px;
  font-weight: 600;
  letter-spacing: 2px;
}

.brand-sub {
  margin-top: 4px;
  font-size: 12px;
  color: rgba(230, 237, 244, 0.72);
}

.nav {
  flex: 1;
  overflow-y: auto;
  padding: 10px 0 20px;
}

.nav-group {
  margin-top: 2px;
}

.nav-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 9px 14px;
  border: 0;
  background: transparent;
  color: #e6edf4;
  font-size: 14px;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
}

.nav-item:hover {
  background: rgba(255, 255, 255, 0.08);
}

.nav-today {
  justify-content: flex-start;
  font-weight: 600;
  color: #bcd0e5;
}

.nav-group-title {
  font-weight: 600;
  letter-spacing: 1px;
}

.nav-chevron {
  font-size: 11px;
  color: rgba(230, 237, 244, 0.7);
}

.nav-group-title[aria-expanded='true'] + .nav-items {
  animation: fade-in 0.15s ease;
}

@keyframes fade-in {
  from {
    opacity: 0;
  }

  to {
    opacity: 1;
  }
}

.nav-sub {
  padding: 7px 14px;
  border-left: 3px solid transparent;
  font-size: 13px;
  color: rgba(230, 237, 244, 0.86);
}

.nav-sub.is-current {
  border-left-color: var(--zx-tint);
  background: rgba(232, 240, 247, 0.14);
  color: #e8f0f7;
}

.content {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.topbar {
  display: flex;
  align-items: center;
  gap: 16px;
  min-height: 56px;
  padding: 0 24px;
  border-bottom: 1px solid var(--zx-line);
  background: var(--zx-paper);
}

.search {
  display: flex;
  align-items: center;
  gap: 8px;
  flex: 0 1 320px;
}

.search-label {
  font-size: 13px;
  color: var(--zx-soft);
}

.search input {
  flex: 1;
  min-width: 0;
  height: 32px;
  padding: 0 10px;
  border: 1px solid var(--zx-line);
  border-radius: 4px;
  background: var(--zx-paper);
  color: var(--zx-ink);
  font-size: 13px;
}

.message-link {
  padding: 4px 10px;
  border: 1px solid var(--zx-line);
  border-radius: 4px;
  color: var(--zx-brand);
  font-size: 13px;
  text-decoration: none;
}

.role-switch {
  display: flex;
  gap: 6px;
  margin-left: auto;
}

.role-switch button {
  padding: 4px 10px;
  border: 1px solid var(--zx-line);
  border-radius: 4px;
  background: var(--zx-paper);
  color: var(--zx-soft);
  font-size: 12px;
  cursor: pointer;
}

.role-switch button.is-active {
  border-color: var(--zx-brand);
  background: var(--zx-tint);
  color: var(--zx-brand);
}

.identity {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  line-height: 1.3;
}

.identity span {
  font-size: 12px;
  color: var(--zx-soft);
}

.logout {
  padding: 5px 12px;
  border: 1px solid var(--zx-line);
  border-radius: 4px;
  background: var(--zx-paper);
  color: var(--zx-soft);
  font-size: 12px;
  cursor: pointer;
}

.main {
  flex: 1;
  overflow: auto;
  padding: 24px;
  background: var(--zx-bg);
}
</style>
