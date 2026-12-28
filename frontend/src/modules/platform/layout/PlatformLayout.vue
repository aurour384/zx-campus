<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { RouterView, useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '../stores/auth';
import { fetchMessages } from '../api/messages';
import { activeGroupOf, buildNavGroups, firstPathOf, roleLabels } from '../utils/navGroups';
import { filterAccessibleMenus } from '../utils/menuSearch';
import { applyRole, applyTheme, isRoleCode, readStoredTheme, saveTheme, type ZxTheme } from '../utils/theme';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();
const searchQuery = ref('');
const searchInput = ref<HTMLInputElement | null>(null);
const expanded = ref<Record<string, boolean>>({});
const theme = ref<ZxTheme>(readStoredTheme());
const unread = ref(0);

const role = computed(() => auth.user?.activeRole ?? null);
const isStudent = computed(() => role.value === 'STUDENT');
const roleText = computed(() => roleLabels[role.value ?? ''] ?? '未分配角色');
const navGroups = computed(() => buildNavGroups(role.value, auth.user?.menus ?? []));
const currentPath = computed(() => route.path);
const activeGroup = computed(() => activeGroupOf(navGroups.value, currentPath.value));
const availableRoles = computed(() => auth.user?.roles ?? []);
const hasMessages = computed(() => (auth.user?.menus ?? []).some((menu) => menu.code === 'platform.messages'));
const night = computed(() => theme.value === 'night');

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

function toggleGroup(groupKey: string): void {
  expanded.value[groupKey] = !(expanded.value[groupKey] ?? true);
}

function openGroupOrItem(groupKey: string): void {
  const group = navGroups.value.find((item) => item.key === groupKey);
  if (!group) {
    return;
  }
  if (group.items.length === 1) {
    void router.push(firstPathOf(group) ?? '/');
    return;
  }
  toggleGroup(groupKey);
}

function roleName(code: string): string {
  return roleLabels[code] ?? code;
}

function toggleTheme(): void {
  theme.value = night.value ? 'paper' : 'night';
  saveTheme(theme.value);
}

async function loadUnread(): Promise<void> {
  if (!hasMessages.value) {
    unread.value = 0;
    return;
  }
  try {
    const messages = await fetchMessages('unread');
    unread.value = messages.length;
  } catch {
    // 消息接口不可用时不显示角标，避免把失败画成 0。
    unread.value = 0;
  }
}

async function switchRole(roleCode: string): Promise<void> {
  if (roleCode === role.value) {
    return;
  }
  await auth.switchRole(roleCode);
  await router.replace('/');
}

async function logout(): Promise<void> {
  await auth.logout();
  await router.push('/login');
}

function onKeydown(event: KeyboardEvent): void {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault();
    searchInput.value?.focus();
  }
}

function onVisibilityChange(): void {
  if (document.visibilityState === 'visible') {
    void loadUnread();
  }
}

watch(
  role,
  (value) => {
    applyRole(isRoleCode(value) ? value : null);
  },
  { immediate: true },
);

watch(
  () => [navGroups.value, currentPath.value] as const,
  () => {
    for (const group of navGroups.value) {
      if (group.items.some((item) => item.path === currentPath.value)) {
        expanded.value[group.key] = true;
      } else if (!(group.key in expanded.value)) {
        expanded.value[group.key] = group.items.length === 1;
      }
    }
  },
  { immediate: true },
);

watch(
  () => route.fullPath,
  () => {
    void loadUnread();
  },
);

onMounted(() => {
  applyTheme(theme.value);
  window.addEventListener('keydown', onKeydown);
  document.addEventListener('visibilitychange', onVisibilityChange);
  void loadUnread();
});

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown);
  document.removeEventListener('visibilitychange', onVisibilityChange);
});
</script>

<template>
  <div class="shell" :class="{ 'shell--student': isStudent }">
    <aside v-if="!isStudent" class="sidebar">
      <router-link class="brand" to="/">
        <span class="brand__title">知行课堂</span>
        <span class="brand__sub">{{ roleText }}端</span>
      </router-link>

      <nav class="nav" aria-label="主导航">
        <router-link class="nav-item nav-today" :class="{ 'is-current': isCurrent('/') }" to="/">今日</router-link>
        <div v-for="group in visibleGroups" :key="group.key" class="nav-group">
          <button
            type="button"
            class="nav-item nav-group-title"
            :aria-expanded="expanded[group.key] !== false"
            @click="openGroupOrItem(group.key)"
          >
            <span class="nav-group-title__full">{{ group.label }}</span>
            <span class="nav-group-title__short" aria-hidden="true">{{ group.short }}</span>
            <span class="nav-chevron" aria-hidden="true">{{ expanded[group.key] === false ? '▸' : '▾' }}</span>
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

      <p class="sidebar__foot">{{ roleText }}端 · 知行课堂</p>
    </aside>

    <div class="content">
      <header class="topbar">
        <router-link v-if="isStudent" class="topbar__brand" to="/">知行课堂</router-link>

        <nav v-if="isStudent" class="top-nav" aria-label="主导航">
          <router-link class="top-nav__item" :class="{ 'is-current': isCurrent('/') }" to="/">今日</router-link>
          <router-link
            v-for="group in visibleGroups"
            :key="group.key"
            class="top-nav__item"
            :class="{ 'is-current': activeGroup?.key === group.key }"
            :to="firstPathOf(group) ?? '/'"
          >
            {{ group.label }}
          </router-link>
        </nav>

        <div class="topbar__tools">
          <label class="search">
            <input
              ref="searchInput"
              v-model="searchQuery"
              type="search"
              placeholder="搜索功能"
              aria-label="搜索功能"
            />
            <kbd class="search__kbd">Ctrl K</kbd>
          </label>

          <router-link v-if="hasMessages" class="icon-link" to="/platform/messages">
            消息
            <span v-if="unread > 0" class="badge">{{ unread }}</span>
          </router-link>

          <button type="button" class="icon-button" @click="toggleTheme">
            {{ night ? '宣纸' : '夜读' }}
          </button>

          <details class="me">
            <summary class="me__summary">
              <strong>{{ auth.user?.displayName }}</strong>
              <span>{{ roleText }}</span>
            </summary>
            <div class="me__menu">
              <p class="me__meta">{{ auth.user?.username }} · {{ roleText }}端</p>
              <div v-if="availableRoles.length > 1" class="me__roles">
                <span class="me__label">切换身份</span>
                <button
                  v-for="code in availableRoles"
                  :key="code"
                  type="button"
                  :class="{ 'is-active': code === role }"
                  @click="switchRole(code)"
                >
                  {{ roleName(code) }}
                </button>
              </div>
              <button type="button" class="me__logout" @click="logout">退出登录</button>
            </div>
          </details>
        </div>
      </header>

      <div v-if="isStudent && activeGroup && activeGroup.items.length > 1" class="subnav" aria-label="二级导航">
        <router-link
          v-for="item in activeGroup.items"
          :key="item.id"
          class="subnav__item"
          :class="{ 'is-current': isCurrent(item.path) }"
          :to="item.path ?? '/'"
        >
          {{ item.name }}
        </router-link>
      </div>

      <main class="main">
        <div class="main__inner">
          <router-view />
        </div>
      </main>
    </div>
  </div>
</template>

<style scoped>
.shell {
  display: flex;
  min-height: 100vh;
  background: var(--zx-bg);
  color: var(--zx-ink);
}

/* ---- 侧栏（教师 / 管理员） ---- */
.sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex: 0 0 220px;
  flex-direction: column;
  height: 100vh;
  background: var(--zx-nav-bg);
  border-right: 1px solid var(--zx-nav-border);
  color: var(--zx-nav-ink);
}

.brand {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 20px 20px 16px;
  border-bottom: 1px solid var(--zx-nav-border);
  color: inherit;
  text-decoration: none;
}

.brand__title {
  font-family: var(--zx-serif);
  font-size: 20px;
  font-weight: 600;
  letter-spacing: 0.1em;
}

.brand__sub {
  color: var(--zx-nav-muted);
  font-size: 12px;
  letter-spacing: 0.08em;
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
  padding: 9px 20px;
  border: 0;
  border-left: 3px solid transparent;
  background: transparent;
  color: var(--zx-nav-ink);
  font: inherit;
  font-size: 14px;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
}

.nav-item:hover {
  background: var(--zx-nav-hover-bg);
}

.nav-today {
  color: var(--zx-nav-ink);
  font-weight: 600;
}

.nav-group-title {
  font-weight: 600;
  letter-spacing: 0.04em;
}

.nav-chevron {
  font-size: 11px;
  color: var(--zx-nav-muted);
}

.nav-group-title__short {
  display: none;
}

.nav-sub {
  padding: 7px 20px 7px 30px;
  color: var(--zx-nav-muted);
  font-size: 13px;
}

.nav-sub:hover {
  color: var(--zx-nav-ink);
}

.nav-sub.is-current,
.nav-today.is-current {
  border-left-color: var(--zx-brand);
  background: var(--zx-nav-active-bg);
  color: var(--zx-nav-active-ink);
  font-weight: 600;
}

.nav-items {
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

.sidebar__foot {
  margin: 0;
  padding: 14px 20px 18px;
  border-top: 1px solid var(--zx-nav-border);
  color: var(--zx-nav-muted);
  font-size: 11px;
  letter-spacing: 0.1em;
}

/* ---- 右侧工作区 ---- */
.content {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.topbar {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  align-items: center;
  gap: 20px;
  min-height: 56px;
  padding: 0 24px;
  border-bottom: 1px solid var(--zx-line);
  background: var(--zx-paper);
}

.topbar__brand {
  color: var(--zx-ink);
  font-family: var(--zx-serif);
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-decoration: none;
  white-space: nowrap;
}

.top-nav {
  display: flex;
  align-items: stretch;
  gap: 4px;
  height: 56px;
  overflow-x: auto;
}

.top-nav__item {
  display: flex;
  align-items: center;
  padding: 0 12px;
  border-bottom: 3px solid transparent;
  color: var(--zx-soft);
  font-size: 14px;
  text-decoration: none;
  white-space: nowrap;
}

.top-nav__item:hover {
  color: var(--zx-ink);
}

.top-nav__item.is-current {
  border-bottom-color: var(--zx-brand);
  color: var(--zx-brand);
  font-weight: 600;
}

.topbar__tools {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-left: auto;
}

.search {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px 0 10px;
  border: 1px solid var(--zx-line-strong);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
}

.search:focus-within {
  border-color: var(--zx-brand);
}

.search input {
  width: 150px;
  height: 32px;
  border: 0;
  outline: none;
  background: transparent;
  color: var(--zx-ink);
  font: inherit;
  font-size: 13px;
}

.search input::placeholder {
  color: var(--zx-soft);
}

.search__kbd {
  padding: 1px 5px;
  border: 1px solid var(--zx-line);
  border-radius: 3px;
  color: var(--zx-soft);
  font-family: var(--zx-font);
  font-size: 10px;
}

.icon-link,
.icon-button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 10px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-soft);
  font: inherit;
  font-size: 13px;
  text-decoration: none;
  cursor: pointer;
}

.icon-link:hover,
.icon-button:hover {
  border-color: var(--zx-brand);
  color: var(--zx-brand);
}

.badge {
  display: inline-grid;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  place-items: center;
  border-radius: 999px;
  background: var(--zx-annotation);
  color: #fff;
  font-size: 11px;
  line-height: 1;
}

.me {
  position: relative;
}

.me__summary {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  color: var(--zx-ink);
  font-size: 13px;
  cursor: pointer;
  list-style: none;
}

.me__summary::-webkit-details-marker {
  display: none;
}

.me__summary span {
  color: var(--zx-soft);
  font-size: 12px;
}

.me[open] .me__summary {
  border-color: var(--zx-brand);
}

.me__menu {
  position: absolute;
  top: calc(100% + 6px);
  right: 0;
  z-index: 20;
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 200px;
  padding: 12px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-card);
  background: var(--zx-paper);
  box-shadow: var(--zx-shadow-float);
}

.me__meta {
  margin: 0;
  color: var(--zx-soft);
  font-size: 12px;
}

.me__roles {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.me__label {
  width: 100%;
  color: var(--zx-soft);
  font-size: 11px;
}

.me__roles button {
  padding: 4px 10px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.me__roles button.is-active {
  border-color: var(--zx-brand);
  background: var(--zx-tint);
  color: var(--zx-brand);
}

.me__logout {
  padding: 6px 10px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: transparent;
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.me__logout:hover {
  border-color: var(--zx-danger);
  color: var(--zx-danger);
}

/* ---- 学生二级导航 ---- */
.subnav {
  display: flex;
  flex-wrap: wrap;
  gap: 20px;
  padding: 0 24px;
  border-bottom: 1px solid var(--zx-line);
  background: var(--zx-paper);
}

.subnav__item {
  padding: 10px 0;
  border-bottom: 2px solid transparent;
  color: var(--zx-soft);
  font-size: 13px;
  text-decoration: none;
}

.subnav__item:hover {
  color: var(--zx-ink);
}

.subnav__item.is-current {
  border-bottom-color: var(--zx-brand);
  color: var(--zx-brand);
  font-weight: 600;
}

.main {
  flex: 1;
  overflow: auto;
  padding: 24px;
}

.main__inner {
  width: 100%;
  margin: 0 auto;
}

.shell--student .main__inner {
  max-width: 1200px;
}

@media (max-width: 1023px) {
  .search__kbd {
    display: none;
  }

  .search input {
    width: 110px;
  }

  .sidebar {
    flex-basis: 72px;
  }

  .brand {
    align-items: center;
    padding: 16px 8px;
  }

  .brand__title {
    font-size: 14px;
    letter-spacing: 0;
    writing-mode: vertical-rl;
  }

  .brand__sub,
  .nav-group-title__full,
  .nav-sub,
  .sidebar__foot {
    display: none;
  }

  .nav-group-title__short {
    display: inline;
  }

  .nav-item {
    justify-content: center;
    padding: 10px 8px;
  }

  .nav-group-title {
    font-size: 13px;
  }

  .nav-chevron {
    display: none;
  }
}

@media (max-width: 767px) {
  .topbar {
    flex-wrap: wrap;
    gap: 10px;
    padding: 8px 16px;
    min-height: 0;
  }

  .topbar__brand {
    font-size: 16px;
  }

  .top-nav {
    order: 3;
    height: 40px;
    width: 100%;
  }

  .top-nav__item {
    padding: 0 10px;
    border-bottom-width: 2px;
  }

  .topbar__tools {
    gap: 8px;
  }

  .search {
    display: none;
  }

  .main {
    padding: 16px;
  }

  .subnav {
    padding: 0 16px;
    gap: 16px;
    overflow-x: auto;
    flex-wrap: nowrap;
  }

  .sidebar {
    flex-basis: 56px;
  }
}
</style>
