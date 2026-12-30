<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue';
import ZxScene from '../components/ZxScene.vue';
import { readLastDoor, rememberLastDoor, roleDoors } from '../utils/roleMeta';
import { applyRole, applyTheme, readStoredTheme, saveTheme, type ZxTheme } from '../utils/theme';

const theme = ref<ZxTheme>(readStoredTheme());
const night = computed(() => theme.value === 'night');
const doorEls = new Map<string, HTMLElement>();

function toggleTheme(): void {
  theme.value = night.value ? 'paper' : 'night';
  saveTheme(theme.value);
}

function setDoorRef(code: string, el: unknown): void {
  // router-link 是组件，模板 ref 拿到的是组件实例，需要取 $el 再聚焦。
  const node = el instanceof HTMLElement ? el : (el as { $el?: unknown } | null)?.$el;
  if (node instanceof HTMLElement) {
    doorEls.set(code, node);
  } else {
    doorEls.delete(code);
  }
}

onMounted(() => {
  // 进入选择页时回到墨色公共主题；端色只在进入某个端后绑定。
  applyRole(null);
  applyTheme(theme.value);
  // 从登录页返回时聚焦上次选择的门笺，键盘用户不必重新找入口。
  const last = readLastDoor();
  if (last) {
    void nextTick(() => doorEls.get(last)?.focus());
  }
});

function accentOf(door: (typeof roleDoors)[number]): string {
  return night.value ? door.accentNight : door.accent;
}

function tintOf(door: (typeof roleDoors)[number]): string {
  return night.value ? door.tintNight : door.tint;
}
</script>

<template>
  <div class="entry">
    <div class="entry__wash" aria-hidden="true"></div>
    <div class="entry__ridge" aria-hidden="true">
      <svg viewBox="0 0 1440 240" preserveAspectRatio="none">
        <path
          class="ridge ridge--far"
          d="M0 168c120-52 208-30 300-62 92-32 138 18 230-6 96-25 148-64 246-40 100 25 154 70 250 48 96-22 168-58 250-30 62 21 120 34 164 52v110H0z"
        />
        <path
          class="ridge ridge--near"
          d="M0 206c140-28 246-6 356-34 110-28 186 12 296-10 112-22 186-40 292-18 104 22 186 44 282 30 74-11 140-8 214-2v68H0z"
        />
      </svg>
    </div>

    <header class="entry__bar">
      <span class="entry__mark">
        <span class="entry__seal" aria-hidden="true">知行</span>
        <span class="entry__wordmark">知行课堂</span>
      </span>
      <button
        type="button"
        class="theme-toggle"
        :aria-label="night ? '切换到宣纸主题' : '切换到夜读主题'"
        @click="toggleTheme"
      >
        <svg v-if="night" viewBox="0 0 16 16" aria-hidden="true">
          <circle cx="8" cy="8" r="3" />
          <path d="M8 1.4v1.6M8 13v1.6M1.4 8H3M13 8h1.6M3.3 3.3l1.1 1.1M11.6 11.6l1.1 1.1M12.7 3.3l-1.1 1.1M4.4 11.6l-1.1 1.1" />
        </svg>
        <svg v-else viewBox="0 0 16 16" aria-hidden="true">
          <path d="M12.9 10.7a5.6 5.6 0 0 1-7.6-7.6 5.9 5.9 0 1 0 7.6 7.6Z" />
        </svg>
        <span>{{ night ? '宣纸' : '夜读' }}</span>
      </button>
    </header>

    <main class="entry__main">
      <div class="entry__brand">
        <p class="entry__eyebrow">书院 · 教务一体化</p>
        <h1>知行课堂</h1>
        <p class="entry__verse">山窗初晓，书声渐起。</p>
        <p class="entry__ask">请选择登录身份</p>
      </div>

      <ul class="doors">
        <li v-for="door in roleDoors" :key="door.code">
          <router-link
            class="door"
            :to="door.path"
            :ref="(el) => setDoorRef(door.code, el)"
            :style="{
              '--door-accent': accentOf(door),
              '--door-tint': tintOf(door),
            }"
            @click="rememberLastDoor(door.code)"
          >
            <span class="door__scene">
              <ZxScene :kind="door.art" />
            </span>
            <span class="door__scene-name">{{ door.scene }}</span>
            <span class="door__name">{{ door.label }}</span>
            <span class="door__sub">{{ door.sub }}</span>
            <span class="door__go">
              <span class="door__go-text">进入</span>
              <span class="door__go-arrow" aria-hidden="true">→</span>
            </span>
          </router-link>
        </li>
      </ul>
    </main>

    <footer class="entry__foot">
      <span>藏书楼的院墙</span>
      <span class="entry__dot" aria-hidden="true">·</span>
      <span>竹窗下的石径</span>
      <span class="entry__dot" aria-hidden="true">·</span>
      <span>临水的桥与留白</span>
    </footer>
  </div>
</template>

<style scoped>
.entry {
  position: relative;
  display: flex;
  flex-direction: column;
  min-height: 100vh;
  padding: 22px clamp(16px, 4vw, 48px) 26px;
  overflow: hidden;
  background:
    radial-gradient(1100px 520px at 50% 114%, var(--zx-tint) 0%, transparent 62%),
    radial-gradient(720px 380px at 88% -12%, color-mix(in srgb, var(--zx-tint) 58%, transparent) 0%, transparent 70%),
    var(--zx-bg);
  color: var(--zx-ink);
}

/* 纸纤维：极细横纹，仅在中央可见，避免整屏发灰 */
.entry__wash {
  position: absolute;
  inset: 0;
  pointer-events: none;
  background-image: repeating-linear-gradient(0deg, var(--zx-line) 0 1px, transparent 1px 4px);
  opacity: 0.16;
  mask-image: radial-gradient(92% 82% at 50% 46%, #000 18%, transparent 86%);
}

/* 远山占下方约 1/3，只作底景，上缘淡出避免横切门笺 */
.entry__ridge {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  z-index: 0;
  height: min(30vh, 230px);
  color: var(--zx-ink);
  pointer-events: none;
  mask-image: linear-gradient(180deg, transparent 0%, #000 34%);
}

.entry__ridge svg {
  width: 100%;
  height: 100%;
}

.ridge {
  fill: currentColor;
}

.ridge--far {
  opacity: 0.042;
}

.ridge--near {
  opacity: 0.062;
}

.entry__bar,
.entry__main,
.entry__foot {
  position: relative;
  z-index: 1;
}

.entry__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: min(1080px, 100%);
  min-height: 40px;
  margin: 0 auto;
}

.entry__mark {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.entry__seal {
  display: grid;
  width: 26px;
  height: 26px;
  place-items: center;
  border: 1px solid var(--zx-annotation);
  border-radius: 2px;
  color: var(--zx-annotation);
  font-family: var(--zx-serif);
  font-size: 10px;
  line-height: 1.05;
  letter-spacing: 0.02em;
  writing-mode: vertical-rl;
}

.entry__wordmark {
  font-family: var(--zx-serif);
  font-size: 14px;
  letter-spacing: 0.24em;
  color: var(--zx-soft);
}

.theme-toggle {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 30px;
  padding: 0 12px;
  border: 1px solid var(--zx-line-strong);
  border-radius: 999px;
  background: color-mix(in srgb, var(--zx-paper) 72%, transparent);
  color: var(--zx-soft);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  transition:
    border-color 0.18s ease,
    color 0.18s ease,
    background-color 0.18s ease;
}

.theme-toggle svg {
  width: 14px;
  height: 14px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.35;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.theme-toggle:hover {
  border-color: var(--zx-ink);
  background: var(--zx-paper);
  color: var(--zx-ink);
}

.entry__main {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: min(1080px, 100%);
  margin: 0 auto;
  padding: 12px 0 20px;
}

.entry__brand {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-bottom: clamp(28px, 4.4vh, 44px);
  text-align: center;
  animation: entry-rise 0.5s ease both;
}

.entry__eyebrow {
  margin: 0 0 14px;
  color: var(--zx-soft);
  font-size: 11px;
  letter-spacing: 0.36em;
  text-indent: 0.36em;
  opacity: 0.9;
}

.entry__brand h1 {
  margin: 0;
  font-family: var(--zx-serif);
  font-size: clamp(36px, 4.4vw, 52px);
  font-weight: 600;
  letter-spacing: 0.16em;
  line-height: 1.32;
  text-indent: 0.08em;
}

.entry__verse {
  margin: 16px 0 0;
  color: var(--zx-soft);
  font-family: var(--zx-serif);
  font-size: 15px;
  letter-spacing: 0.18em;
  text-indent: 0.18em;
}

.entry__ask {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  margin: 26px 0 0;
  color: var(--zx-ink);
  font-size: 12px;
  letter-spacing: 0.2em;
  text-indent: 0.2em;
}

.entry__ask::before,
.entry__ask::after {
  content: '';
  width: 32px;
  height: 1px;
  background: var(--zx-line-strong);
}

.doors {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 24px;
  width: 100%;
  margin: 0;
  padding: 0;
  list-style: none;
}

.doors > li {
  display: flex;
  animation: entry-rise 0.5s ease both;
}

.doors > li:nth-child(1) {
  animation-delay: 0.04s;
}

.doors > li:nth-child(2) {
  animation-delay: 0.1s;
}

.doors > li:nth-child(3) {
  animation-delay: 0.16s;
}

.door {
  position: relative;
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 336px;
  padding: 20px 22px 16px;
  overflow: hidden;
  border: 1px solid var(--zx-line);
  border-radius: var(--zx-radius-card);
  background: linear-gradient(180deg, color-mix(in srgb, var(--door-tint) 46%, var(--zx-paper)) 0%, var(--zx-paper) 44%);
  color: inherit;
  text-decoration: none;
  transition:
    transform 0.22s ease,
    box-shadow 0.22s ease,
    border-color 0.22s ease;
}

/* 端色门楣：向右渐隐，比整条实线更像一笔题签 */
.door::before {
  content: '';
  position: absolute;
  top: 0;
  right: 0;
  left: 0;
  height: 3px;
  border-radius: var(--zx-radius-card) var(--zx-radius-card) 0 0;
  background: linear-gradient(
    90deg,
    var(--door-accent) 0%,
    color-mix(in srgb, var(--door-accent) 62%, transparent) 42%,
    color-mix(in srgb, var(--door-accent) 14%, transparent) 100%
  );
  pointer-events: none;
}

.door:hover,
.door:focus-visible {
  transform: translateY(-4px);
  border-color: color-mix(in srgb, var(--door-accent) 62%, var(--zx-line));
  box-shadow: 0 20px 40px color-mix(in srgb, var(--door-accent) 15%, transparent);
}

.door:focus,
.door:focus-visible {
  outline: 2px solid var(--door-accent);
  outline-offset: 3px;
}

.door__scene {
  display: block;
  height: 146px;
  margin: 2px -8px 0;
  padding: 6px 10px 0;
  border-radius: var(--zx-radius-control);
  background: radial-gradient(64% 86% at 50% 100%, var(--door-tint) 0%, transparent 74%);
  color: color-mix(in srgb, var(--door-accent) 42%, var(--zx-ink));
  opacity: 0.85;
  transition:
    opacity 0.22s ease,
    color 0.22s ease;
}

.door:hover .door__scene,
.door:focus-visible .door__scene {
  color: color-mix(in srgb, var(--door-accent) 58%, var(--zx-ink));
  opacity: 1;
}

.door__scene-name {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 10px;
  color: var(--zx-soft);
  font-family: var(--zx-serif);
  font-size: 12px;
  letter-spacing: 0.18em;
}

.door__scene-name::before {
  content: '';
  width: 14px;
  height: 1px;
  background: var(--door-accent);
  opacity: 0.7;
}

.door__name {
  margin-top: 10px;
  color: var(--zx-ink);
  font-family: var(--zx-serif);
  font-size: 26px;
  font-weight: 600;
  line-height: 1.45;
  letter-spacing: 0.06em;
}

.door__sub {
  margin-top: 4px;
  color: var(--zx-soft);
  font-size: 13px;
}

.door__go {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  margin-top: auto;
  padding-top: 14px;
  border-top: 1px dashed color-mix(in srgb, var(--zx-line) 76%, transparent);
  color: var(--door-accent);
  font-size: 13px;
  font-weight: 600;
  letter-spacing: 0.08em;
}

.door__go-arrow {
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  border: 1px solid color-mix(in srgb, var(--door-accent) 30%, transparent);
  border-radius: 50%;
  font-size: 12px;
  line-height: 1;
  transition:
    transform 0.2s ease,
    background-color 0.2s ease,
    border-color 0.2s ease,
    color 0.2s ease;
}

.door:hover .door__go-arrow,
.door:focus-visible .door__go-arrow {
  border-color: var(--door-accent);
  background: var(--door-accent);
  color: var(--zx-brand-ink);
  transform: translateX(3px);
}

.entry__foot {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
  color: var(--zx-soft);
  font-size: 12px;
  letter-spacing: 0.14em;
  opacity: 0.85;
}

.entry__dot {
  color: var(--zx-annotation);
}

@keyframes entry-rise {
  from {
    opacity: 0;
    transform: translateY(12px);
  }

  to {
    opacity: 1;
    transform: none;
  }
}

@media (max-width: 1023px) {
  .doors {
    gap: 16px;
  }

  .door {
    min-height: 316px;
    padding: 16px 18px 14px;
  }

  .door__scene {
    height: 132px;
  }

  .door__name {
    font-size: 22px;
    line-height: 1.5;
  }
}

@media (max-width: 767px) {
  .entry {
    padding: 16px 16px 22px;
  }

  .entry__main {
    justify-content: flex-start;
    padding-top: 18px;
  }

  .entry__eyebrow {
    margin-bottom: 10px;
    letter-spacing: 0.26em;
  }

  .entry__brand {
    margin-bottom: 26px;
  }

  .entry__verse {
    margin-top: 12px;
    font-size: 14px;
  }

  .entry__ask {
    margin: 22px 0 0;
  }

  .doors {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .doors > li {
    animation: none;
  }

  .door {
    display: grid;
    grid-template-columns: 84px 1fr auto;
    grid-template-areas:
      'scene name go'
      'scene sub go';
    min-height: 104px;
    padding: 12px 14px;
    border-left: 3px solid var(--door-accent);
    align-items: center;
    column-gap: 14px;
  }

  .door::before {
    display: none;
  }

  .door:hover,
  .door:focus-visible {
    transform: none;
  }

  .door__scene {
    grid-area: scene;
    width: 84px;
    height: 76px;
    margin: 0;
    padding: 0;
    background: none;
  }

  /* 缩小后的线稿容易糊成浅灰，窄屏加粗一点仍保持轻 */
  .door__scene :deep(.scene-ink) {
    stroke-width: 2.1;
    opacity: 0.62;
  }

  .door__go-text {
    display: none;
  }

  .door__go-arrow {
    width: 22px;
    height: 22px;
    font-size: 11px;
  }

  .door__scene-name {
    display: none;
  }

  .door__name {
    grid-area: name;
    margin: 0;
    font-size: 20px;
    line-height: 1.4;
  }

  .door__sub {
    grid-area: sub;
    margin: 0;
    font-size: 12px;
  }

  .door__go {
    grid-area: go;
    display: inline-flex;
    margin: 0;
    padding: 0;
    border-top: 0;
    font-size: 12px;
  }

  .entry__foot {
    display: none;
  }
}
</style>
