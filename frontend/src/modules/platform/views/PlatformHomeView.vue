<script setup lang="ts">
import { computed } from 'vue';
import { useAuthStore } from '../stores/auth';
import { buildNavGroups, roleLabels } from '../utils/navGroups';

const auth = useAuthStore();

const groups = computed(() => buildNavGroups(auth.user?.activeRole, auth.user?.menus ?? []));
const roleText = computed(() => roleLabels[auth.user?.activeRole ?? ''] ?? '未分配角色');
const today = computed(() =>
  new Date().toLocaleDateString('zh-CN', { year: 'numeric', month: 'long', day: 'numeric', weekday: 'long' }),
);
const guide = computed(() => {
  const guides: Record<string, string> = {
    STUDENT: '先看下一节课，再看老师留下的那句话。',
    TEACHER: '今天教什么，接着批哪份。',
    ADMIN: '先看分工与排课，再处理待办。',
  };
  return guides[auth.user?.activeRole ?? ''] ?? '请从左侧目录进入已授权的功能。';
});
</script>

<template>
  <section class="platform-home">
    <p class="home-date">{{ today }}</p>
    <h1 class="home-title">今日</h1>
    <p class="home-guide">{{ auth.user?.displayName }} · {{ guide }}</p>

    <div v-if="groups.length > 0" class="home-groups">
      <section v-for="group in groups" :key="group.key" class="home-group">
        <h2 class="home-group-title">{{ group.label }}</h2>
        <div class="home-links">
          <router-link v-for="item in group.items" :key="item.id" class="home-link" :to="item.path ?? '/'">
            {{ item.name }}
          </router-link>
        </div>
      </section>
    </div>
    <p v-else class="home-empty">当前身份（{{ roleText }}）暂无可用菜单，请联系管理员分配菜单权限。</p>
  </section>
</template>

<style scoped>
.platform-home {
  max-width: 880px;
}

.home-date {
  margin: 0;
  color: var(--zx-soft);
  font-size: 13px;
}

.home-title {
  margin: 4px 0 8px;
  color: var(--zx-ink);
  font-size: 28px;
  line-height: 40px;
}

.home-guide {
  margin: 0 0 24px;
  color: var(--zx-soft);
}

.home-groups {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.home-group {
  padding: 16px 18px;
  border: 1px solid var(--zx-line);
  border-radius: 8px;
  background: var(--zx-paper);
}

.home-group-title {
  margin: 0 0 10px;
  color: var(--zx-ink);
  font-size: 16px;
}

.home-links {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.home-link {
  padding: 8px 14px;
  border: 1px solid var(--zx-line);
  border-radius: 6px;
  background: var(--zx-paper);
  color: var(--zx-brand);
  font-size: 14px;
  text-decoration: none;
}

.home-link:hover {
  border-color: var(--zx-brand);
  background: var(--zx-tint);
}

.home-empty {
  margin-top: 20px;
  color: var(--zx-soft);
}
</style>
