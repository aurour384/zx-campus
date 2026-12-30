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
const drawerOpen = ref(false);
const isMobile = ref(false);

const role = computed(() => auth.user?.activeRole ?? null);
const isStudent = computed(() => role.value === 'STUDENT');
const isTeacher = computed(() => role.value === 'TEACHER');
const roleText = computed(() => roleLabels[role.value ?? ''] ?? '未分配角色');
const roleBadge = computed(() => (isStudent.value ? '学生' : isTeacher.value ? '教师' : '管理员'));
const spaceLabel = computed(() => (isStudent.value ? '学习空间' : isTeacher.value ? '教学空间' : '管理空间'));
const navGroups = computed(() => buildNavGroups(role.value, auth.user?.menus ?? []));
const currentPath = computed(() => route.path);
const activeGroup = computed(() => activeGroupOf(navGroups.value, currentPath.value));
const availableRoles = computed(() => auth.user?.roles ?? []);
const hasMessages = computed(() => (auth.user?.menus ?? []).some((menu) => menu.code === 'platform.messages'));
const night = computed(() => theme.value === 'night');

const dateText = computed(() => {
  const now = new Date();
  return now.toLocaleDateString('zh-CN', { month: 'long', day: 'numeric', weekday: 'long' });
});

const visibleGroups = computed(() => {
  const query = searchQuery.value.trim();
  if (!query) {
    return navGroups.value;
  }
  return navGroups.value
    .map((group) => ({ ...group, items: filterAccessibleMenus(group.items, query) }))
    .filter((group) => group.items.length > 0);
});

const crumbs = computed(() => {
  const items: Array<{ label: string; path?: string }> = [ { label: spaceLabel.value, path: '/' } ];
  const group = activeGroup.value;
  if (!group) {
    return items;
  }
  items.push({ label: group.label, path: firstPathOf(group) ?? '/' });
  const hit = group.items.find((item) => item.path === currentPath.value);
  if (hit) {
    items.push({ label: hit.name });
  }
  return items;
});

const bottomItems = computed(() => [ { key: 'today', label: '今日', path: '/' }, ...navGroups.value.slice(0, 3).map((group) => ({ key: group.key, label: group.short, path: firstPathOf(group) ?? '/' })) ]);

function isCurrent(path: string | null): boolean {
  return Boolean(path) && path === currentPath.value;
}

function isGroupActive(groupKey: string): boolean {
  return activeGroup.value?.key === groupKey;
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
  if (event.key === 'Escape' && drawerOpen.value) {
    drawerOpen.value = false;
  }
}

function onResize(): void {
  isMobile.value = window.innerWidth < 768;
  if (!isMobile.value) {
    drawerOpen.value = false;
  }
}

function onVisibilityChange(): void {
  if (document.visibilityState === 'visible') {
    void loadUnread();
  }
}

function navigate(path: string | null | undefined): void {
  if (!path) {
    return;
  }
  drawerOpen.value = false;
  void router.push(path);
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
    drawerOpen.value = false;
    void loadUnread();
  },
);

onMounted(() => {
  applyTheme(theme.value);
  onResize();
  window.addEventListener('keydown', onKeydown);
  window.addEventListener('resize', onResize);
  document.addEventListener('visibilitychange', onVisibilityChange);
  void loadUnread();
});

onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown);
  window.removeEventListener('resize', onResize);
  document.removeEventListener('visibilitychange', onVisibilityChange);
});
</script>

<template>
  <div class="shell">
    <aside class="sidebar" :class="{ 'sidebar--open': drawerOpen }" aria-label="主导航">
      <router-link class="brand" to="/" @click="drawerOpen = false">
        <span class="brand__title">知行课堂</span>
        <span class="brand__badge">{{ roleBadge }}</span>
      </router-link>

      <nav class="nav">
        <button
          type="button"
          class="nav-group nav-group--today"
          :class="{ 'is-current': isCurrent('/') }"
          @click="navigate('/')"
        >
          今日
        </button>

        <div v-for="group in visibleGroups" :key="group.key" class="nav-group">
          <button
            type="button"
            class="nav-group__title"
            :class="{ 'is-current-group': isGroupActive(group.key) }"
            :aria-expanded="expanded[group.key] !== false"
            @click="openGroupOrItem(group.key)"
          >
            {{ group.label }}
            <span class="nav-chevron" aria-hidden="true">{{ expanded[group.key] === false ? '▸' : '▾' }}</span>
          </button>
          <div v-if="expanded[group.key] !== false" class="nav-items">
            <button
              v-for="item in group.items"
              :key="item.id"
              type="button"
              class="nav-sub"
              :class="{ 'is-current': isCurrent(item.path) }"
              @click="navigate(item.path)"
            >
              {{ item.name }}
            </button>
          </div>
        </div>
      </nav>

      <div class="sidebar__foot">
        <p class="sidebar__motto">{{ isStudent ? '今天先完成一件事。' : '让每一步都有来处。' }}</p>
        <div class="me">
          <div class="me__who">
            <strong>{{ auth.user?.displayName }}</strong>
            <span>{{ roleText }}{{ isStudent ? '' : '端' }} · {{ auth.user?.username }}</span>
          </div>
          <div v-if="availableRoles.length > 1" class="me__roles">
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
      </div>
    </aside>

    <div v-if="isMobile" class="drawer-mask" :class="{ 'is-open': drawerOpen }" @click="drawerOpen = false" />

    <div class="content">
      <header class="topbar">
        <button
          v-if="isMobile"
          type="button"
          class="topbar__menu"
          :aria-expanded="drawerOpen"
          aria-controls="main-nav"
          @click="drawerOpen = !drawerOpen"
        >
          <span class="topbar__menu-icon" aria-hidden="true">☰</span>
          菜单
        </button>

        <div class="topbar__space">
          <span class="topbar__space-name">{{ spaceLabel }}</span>
          <span class="topbar__date">{{ dateText }}</span>
        </div>

        <div class="topbar__crumbs" aria-label="面包屑">
          <template v-for="(crumb, index) in crumbs" :key="crumb.label + index">
            <span v-if="index > 0" class="crumbs__sep" aria-hidden="true">/</span>
            <router-link v-if="crumb.path && index < crumbs.length - 1" class="crumbs__link" :to="crumb.path">{{ crumb.label }}</router-link>
            <span v-else class="crumbs__current">{{ crumb.label }}</span>
          </template>
        </div>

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

          <router-link v-if="hasMessages" class="icon-link" to="/platform/messages" aria-label="消息中心">
            <span aria-hidden="true">✉</span>
            <span v-if="unread > 0" class="badge">{{ unread }}</span>
          </router-link>

          <button type="button" class="icon-button" :aria-label="night ? '切换宣纸主题' : '切换夜读主题'" @click="toggleTheme">
            {{ night ? '☀' : '☾' }}
          </button>
        </div>
      </header>

      <main class="main">
        <div class="main__inner">
          <router-view />
        </div>
      </main>

      <nav v-if="isMobile" class="bottom-nav" aria-label="底部导航">
        <button
          v-for="item in bottomItems"
          :key="item.key"
          type="button"
          class="bottom-nav__item"
          :class="{ 'is-current': isCurrent(item.path) }"
          @click="navigate(item.path)"
        >
          {{ item.label }}
        </button>
      </nav>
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

/* ---- 侧栏 248px ---- */
.sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex: 0 0 var(--zx-sidebar-width);
  flex-direction: column;
  height: 100vh;
  background: var(--zx-nav-bg);
  border-right: 1px solid var(--zx-nav-border);
  color: var(--zx-nav-ink);
  overflow-y: auto;
}

.brand {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 8px;
  padding: 22px 20px 18px;
  border-bottom: 1px solid var(--zx-nav-border);
  color: inherit;
  text-decoration: none;
}

.brand__title {
  font-family: var(--zx-serif);
  font-size: 22px;
  font-weight: 600;
  letter-spacing: 0.12em;
}

.brand__badge {
  padding: 1px 8px;
  border: 1px solid currentColor;
  border-radius: 999px;
  color: var(--zx-brand);
  font-size: 11px;
  letter-spacing: 0.08em;
  background: var(--zx-paper);
}

html[data-role='ADMIN'] .brand__badge {
  color: var(--zx-brand);
}

.nav {
  display: flex;
  flex: 1;
  flex-direction: column;
  gap: 2px;
  padding: 14px 10px;
}

.nav-group {
  display: flex;
  flex-direction: column;
}

.nav-group--today {
  align-items: flex-start;
  margin-bottom: 6px;
  padding: 9px 12px;
  border: 0;
  border-left: 3px solid transparent;
  border-radius: var(--zx-radius-control);
  background: transparent;
  color: var(--zx-nav-ink);
  font: inherit;
  font-size: 15px;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
}

.nav-group--today:hover {
  background: var(--zx-nav-hover-bg);
}

.nav-group--today.is-current {
  border-left-color: var(--zx-brand);
  background: var(--zx-nav-active-bg);
  color: var(--zx-nav-active-ink);
}

.nav-group__title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 9px 12px;
  border: 0;
  border-left: 3px solid transparent;
  border-radius: var(--zx-radius-control);
  background: transparent;
  color: var(--zx-nav-ink);
  font: inherit;
  font-size: 14px;
  font-weight: 600;
  letter-spacing: 0.03em;
  text-align: left;
  cursor: pointer;
}

.nav-group__title:hover {
  background: var(--zx-nav-hover-bg);
}

.nav-group__title.is-current-group {
  border-left-color: var(--zx-brand);
  background: var(--zx-nav-active-bg);
  color: var(--zx-nav-active-ink);
}

.nav-chevron {
  color: var(--zx-nav-muted);
  font-size: 11px;
}

.nav-items {
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 2px 0 6px;
}

.nav-sub {
  width: 100%;
  padding: 7px 12px 7px 26px;
  border: 0;
  border-left: 3px solid transparent;
  border-radius: var(--zx-radius-control);
  background: transparent;
  color: var(--zx-nav-muted);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}

.nav-sub:hover {
  background: var(--zx-nav-hover-bg);
  color: var(--zx-nav-ink);
}

.nav-sub.is-current {
  border-left-color: var(--zx-brand);
  background: var(--zx-nav-active-bg);
  color: var(--zx-nav-active-ink);
  font-weight: 600;
}

.sidebar__foot {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px 16px 18px;
  border-top: 1px solid var(--zx-nav-border);
}

.sidebar__motto {
  margin: 0;
  color: var(--zx-nav-muted);
  font-family: var(--zx-serif);
  font-size: 13px;
  letter-spacing: 0.06em;
}

.me {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.me__who {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.me__who strong {
  font-size: 14px;
}

.me__who span {
  color: var(--zx-nav-muted);
  font-size: 12px;
}

.me__roles {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.me__roles button {
  padding: 3px 9px;
  border: 1px solid var(--zx-nav-border);
  border-radius: 999px;
  background: transparent;
  color: var(--zx-nav-muted);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.me__roles button.is-active {
  border-color: var(--zx-brand);
  background: var(--zx-nav-active-bg);
  color: var(--zx-nav-active-ink);
}

.me__logout {
  align-self: flex-start;
  padding: 3px 9px;
  border: 1px solid var(--zx-nav-border);
  border-radius: 999px;
  background: transparent;
  color: var(--zx-nav-muted);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.me__logout:hover {
  border-color: var(--zx-danger);
  color: var(--zx-danger);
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
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 18px;
  min-height: 64px;
  padding: 0 24px;
  border-bottom: 1px solid var(--zx-line);
  background: var(--zx-bg);
}

.topbar__menu {
  display: none;
  align-items: center;
  gap: 4px;
  padding: 6px 10px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-ink);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.topbar__menu-icon {
  font-size: 15px;
}

.topbar__space {
  display: flex;
  flex-direction: column;
  gap: 1px;
  min-width: 0;
}

.topbar__space-name {
  color: var(--zx-soft);
  font-size: 11px;
  letter-spacing: 0.12em;
}

.topbar__date {
  color: var(--zx-ink);
  font-family: var(--zx-serif);
  font-size: 14px;
  font-weight: 600;
  white-space: nowrap;
}

.topbar__crumbs {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  overflow: hidden;
  color: var(--zx-soft);
  font-size: 13px;
}

.crumbs__link {
  color: var(--zx-soft);
  text-decoration: none;
  white-space: nowrap;
}

.crumbs__link:hover {
  color: var(--zx-brand);
}

.crumbs__current {
  overflow: hidden;
  color: var(--zx-ink);
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.crumbs__sep {
  color: var(--zx-line-strong);
}

.topbar__tools {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-left: auto;
}

.search {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 8px 0 12px;
  border: 1px solid var(--zx-line-strong);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
}

.search:focus-within {
  border-color: var(--zx-brand);
}

.search input {
  width: 150px;
  height: 34px;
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
  border-radius: var(--zx-radius-control);
  color: var(--zx-soft);
  font-family: var(--zx-font);
  font-size: 10px;
}

.icon-link,
.icon-button {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  width: 36px;
  height: 36px;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-control);
  background: var(--zx-paper);
  color: var(--zx-soft);
  font: inherit;
  font-size: 14px;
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
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  place-items: center;
  border-radius: 999px;
  background: var(--zx-due);
  color: #fff;
  font-size: 10px;
  line-height: 1;
}

.main {
  flex: 1;
  padding: 28px 32px 48px;
}

.main__inner {
  width: 100%;
  max-width: var(--zx-content-max);
  margin: 0 auto;
}

/* ---- 移动端：抽屉 + 底部导航 ---- */
.drawer-mask {
  display: none;
}

@media (max-width: 1023px) {
  .search__kbd {
    display: none;
  }

  .search input {
    width: 110px;
  }

  .topbar__crumbs {
    display: none;
  }
}

@media (max-width: 767px) {
  .shell {
    flex-direction: column;
  }

  .sidebar {
    position: fixed;
    inset: 0 auto 0 0;
    z-index: 60;
    width: min(82vw, 300px);
    transform: translateX(-105%);
    transition: transform 0.22s ease;
    box-shadow: var(--zx-shadow-float);
  }

  .sidebar--open {
    transform: translateX(0);
  }

  .drawer-mask {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 55;
    background: rgb(18 27 31 / 42%);
    opacity: 0;
    pointer-events: none;
    transition: opacity 0.22s ease;
  }

  .drawer-mask.is-open {
    opacity: 1;
    pointer-events: auto;
  }

  .topbar {
    flex-wrap: wrap;
    gap: 10px;
    padding: 10px 16px;
    min-height: 0;
  }

  .topbar__menu {
    display: inline-flex;
  }

  .topbar__space {
    order: 2;
  }

  .topbar__tools {
    order: 3;
    width: 100%;
    margin-left: 0;
  }

  .search {
    flex: 1;
  }

  .search input {
    width: 100%;
  }

  .main {
    padding: 18px 16px 96px;
  }

  .bottom-nav {
    position: fixed;
    right: 0;
    bottom: 0;
    left: 0;
    z-index: 40;
    display: flex;
    justify-content: space-around;
    padding: 8px 8px calc(8px + env(safe-area-inset-bottom));
    border-top: 1px solid var(--zx-line);
    background: var(--zx-paper);
  }

  .bottom-nav__item {
    flex: 1;
    padding: 8px 4px;
    border: 0;
    border-radius: var(--zx-radius-control);
    background: transparent;
    color: var(--zx-soft);
    font: inherit;
    font-size: 12px;
    cursor: pointer;
  }

  .bottom-nav__item.is-current {
    background: var(--zx-tint);
    color: var(--zx-brand);
    font-weight: 600;
  }
}
</style>
