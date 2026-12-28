import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import 'element-plus/dist/index.css';
import App from './App.vue';
import { http } from './api/http';
import router from './router';
import { initTheme } from './modules/platform/utils/theme';
import './styles/base.css';

// 首帧前绑定主题，避免宣纸/夜读切换时闪白。
initTheme();

// 启动时预先获取 CSRF 令牌，避免首次变更请求因缺少 XSRF-TOKEN Cookie 被拒绝
http.get('/csrf').catch(() => undefined);

createApp(App).use(createPinia()).use(router).use(ElementPlus).mount('#app');
