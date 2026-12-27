<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { SESSION_EXPIRED_EVENT } from '@/api/http';
import { useAuthStore } from '../stores/auth';
import { filterAccessibleMenus } from '../utils/menuSearch';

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
const searchQuery = ref('');
const activeResultIndex = ref(-1);
const searchInput = ref<HTMLInputElement | null>(null);
const searchResults = computed(() => filterAccessibleMenus(menus.value, searchQuery.value));
const hasSearchQuery = computed(() => searchQuery.value.trim().length > 0);
const activeResultId = computed(() => {
  const active = searchResults.value[activeResultIndex.value];
  return active ? `menu-search-result-${active.id}` : undefined;
});

watch(
  () => auth.user?.activeRole,
  () => {
    searchQuery.value = '';
    activeResultIndex.value = -1;
  },
);

function resetSearch(): void {
  searchQuery.value = '';
  activeResultIndex.value = -1;
}

function handleSearchInput(): void {
  activeResultIndex.value = searchResults.value.length > 0 ? 0 : -1;
}

function handleSearchKeydown(event: KeyboardEvent): void {
  if (event.key === 'ArrowDown') {
    event.preventDefault();
    if (searchResults.value.length > 0) {
      activeResultIndex.value = (activeResultIndex.value + 1) % searchResults.value.length;
    }
  } else if (event.key === 'ArrowUp') {
    event.preventDefault();
    if (searchResults.value.length > 0) {
      activeResultIndex.value =
        (activeResultIndex.value - 1 + searchResults.value.length) % searchResults.value.length;
    }
  } else if (event.key === 'Enter') {
    event.preventDefault();
    const selected = searchResults.value[activeResultIndex.value] ?? searchResults.value[0];
    if (selected) {
      openSearchResult(selected);
    }
  } else if (event.key === 'Escape') {
    event.preventDefault();
    resetSearch();
    searchInput.value?.focus();
  }
}

function openSearchResult(menu: { path: string | null }): void {
  if (menu.path && menu.path !== route.path) {
    void router.push(menu.path);
  }
  resetSearch();
}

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
        <div class="header-search" role="search">
          <input
            ref="searchInput"
            v-model="searchQuery"
            class="search-input"
            type="search"
            placeholder="搜索当前身份可访问的菜单或功能"
            aria-label="搜索当前身份可访问的菜单与功能"
            role="combobox"
            aria-controls="menu-search-results"
            :aria-expanded="hasSearchQuery"
            :aria-activedescendant="activeResultId"
            autocomplete="off"
            @input="handleSearchInput"
            @keydown="handleSearchKeydown"
          />
          <div v-if="hasSearchQuery" class="search-popover">
            <p class="search-count">{{ searchResults.length }} 项可访问结果</p>
            <ul id="menu-search-results" class="search-results" role="listbox">
              <li
                v-for="(menu, index) in searchResults"
                :id="`menu-search-result-${menu.id}`"
                :key="menu.id"
                role="option"
                :aria-selected="index === activeResultIndex"
              >
                <button
                  type="button"
                  class="search-result"
                  :class="{ active: index === activeResultIndex }"
                  @click="openSearchResult(menu)"
                  @mouseenter="activeResultIndex = index"
                >
                  <span>{{ menu.name }}</span>
                  <code>{{ menu.path }}</code>
                </button>
              </li>
              <li v-if="searchResults.length === 0" class="search-empty" role="presentation">
                没有匹配的菜单或功能
              </li>
            </ul>
          </div>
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

.header-search {
  position: relative;
  flex: 1;
  max-width: 420px;
  margin: 0 24px;
}

.search-input {
  width: 100%;
  box-sizing: border-box;
  padding: 8px 10px;
  border: 1px solid var(--zx-line);
  border-radius: 6px;
  background: var(--zx-paper);
  color: var(--zx-ink);
  font: inherit;
}

.search-input:focus {
  border-color: var(--zx-brand);
  outline: 2px solid rgb(64 120 255 / 18%);
}

.search-popover {
  position: absolute;
  z-index: 20;
  top: calc(100% + 6px);
  left: 0;
  right: 0;
  padding: 6px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
  box-shadow: 0 8px 24px rgb(0 0 0 / 12%);
}

.search-count {
  margin: 2px 6px 6px;
  color: var(--zx-soft);
  font-size: 12px;
}

.search-results {
  max-height: 280px;
  margin: 0;
  padding: 0;
  overflow: auto;
  list-style: none;
}

.search-result {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
  padding: 8px 10px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--zx-ink);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.search-result:hover,
.search-result.active {
  background: rgb(64 120 255 / 10%);
}

.search-result code {
  overflow: hidden;
  color: var(--zx-soft);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.search-empty {
  padding: 8px 10px;
  color: var(--zx-soft);
  font-size: 13px;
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
