<script setup lang="ts">
import { computed } from 'vue';
import { useAuthStore } from '../stores/auth';

const auth = useAuthStore();
const menus = computed(() => (auth.user?.menus ?? []).filter((menu) => menu.path !== null));
</script>

<template>
  <section class="platform-home">
    <h2>你好，{{ auth.user?.displayName }}</h2>
    <p class="home-tip">当前身份：{{ auth.user?.username }}。请从左侧菜单进入已授权的功能。</p>

    <div v-if="menus.length > 0" class="home-links">
      <router-link v-for="menu in menus" :key="menu.id" class="home-link" :to="menu.path ?? '/'">
        {{ menu.name }}
      </router-link>
    </div>
    <p v-else class="home-empty">当前身份暂无可用菜单，请联系管理员分配菜单权限。</p>
  </section>
</template>

<style scoped>
.platform-home h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.home-tip {
  color: var(--zx-soft);
}

.home-links {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 20px;
}

.home-link {
  padding: 10px 16px;
  border: 1px solid var(--zx-line);
  border-radius: 6px;
  background: var(--zx-paper);
  color: var(--zx-brand);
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
