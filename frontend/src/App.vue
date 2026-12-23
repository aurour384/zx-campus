<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';

const route = useRoute();
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '工作台');
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <span class="brand">知行课堂</span>
      <span class="app-header__note">工程骨架 · 业务模块待接入</span>
    </header>
    <div class="app-body">
      <aside class="app-sidebar">
        <p class="app-sidebar__title">导航</p>
        <p class="app-sidebar__hint">菜单与数据范围由 platform 模块接入</p>
      </aside>
      <main class="app-main">
        <h1 class="app-main__title">{{ pageTitle }}</h1>
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-body {
  display: flex;
  flex: 1;
  min-height: 0;
}

.app-sidebar {
  width: 220px;
  padding: 20px 16px;
  background: var(--zx-paper);
  border-right: 1px solid var(--zx-line);
}

.app-sidebar__title {
  margin: 0 0 8px;
  font-weight: 600;
  color: var(--zx-ink);
}

.app-sidebar__hint {
  margin: 0;
  font-size: 12px;
  color: var(--zx-soft);
}

.app-main__title {
  margin: 0 0 16px;
  font-size: 20px;
  font-weight: 600;
}
</style>
