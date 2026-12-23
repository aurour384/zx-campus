<script setup lang="ts">
import { useRoute } from 'vue-router';

const route = useRoute();
</script>

<template>
  <section class="platform-placeholder">
    <h2>{{ route.meta.title ?? '功能建设中' }}</h2>
    <p>该菜单对应的功能属于后续任务范围，当前仅提供登录后的菜单占位入口。</p>
  </section>
</template>

<style scoped>
.platform-placeholder h2 {
  margin: 0 0 8px;
  font-size: 20px;
}

.platform-placeholder p {
  color: var(--zx-soft);
}
</style>
