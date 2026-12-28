<script setup lang="ts">
/**
 * 国风线稿：只作装饰，不承载信息。
 * 素材未到位时用细线与端色顶线替代整幅插画，关闭动效或弱网不影响入口。
 */
defineProps<{ kind: 'hall' | 'bamboo' | 'water' }>();
</script>

<template>
  <svg class="scene" viewBox="0 0 320 160" fill="none" aria-hidden="true" focusable="false">
    <g v-if="kind === 'hall'" class="scene-ink">
      <path d="M32 62h256" />
      <path d="M44 62 78 40h164l34 22" />
      <path d="M60 78h200v56H60z" />
      <path d="M60 78 92 60h136l32 18" />
      <path d="M88 92h48v42H88zM184 92h48v42h-48z" />
      <path d="M100 92v42M124 92v42M196 92v42M220 92v42" />
      <path d="M88 113h48M184 113h48" />
      <path d="M148 96h24v38h-24z" />
      <path d="M20 134h280" />
      <path d="M28 148h264" opacity="0.5" />
    </g>
    <g v-else-if="kind === 'bamboo'" class="scene-ink">
      <path d="M188 30h96v96h-96z" />
      <path d="M188 62h96M188 94h96M236 30v96" />
      <path d="M36 152c6-38 4-70-2-104" />
      <path d="M70 152c-4-32-2-62 6-92" />
      <path d="M36 96c-14-6-20-16-22-28M70 88c14-4 22-14 24-26M40 122c-12-2-20-8-26-18M74 112c12 0 22-6 28-14" />
      <path d="M132 132c14-10 32-12 46-6 10 4 12 12 2 16" />
      <path d="M126 142c22-4 44-2 64 4" />
      <path d="M96 140h18v10H96z" />
      <path d="M170 148h96" opacity="0.5" />
    </g>
    <g v-else class="scene-ink">
      <path d="M18 118c26-26 44-38 62-38s34 12 60 38" opacity="0.55" />
      <path d="M206 118c20-18 34-26 50-26s32 8 48 26" opacity="0.4" />
      <path d="M228 104h72" />
      <path d="M96 128c14-10 34-10 48 0" />
      <path d="M76 138c22-8 52-8 74 0" />
      <path d="M62 148c28-6 60-6 88 0" opacity="0.5" />
      <path d="M28 140l32-12 34 12-34 10z" />
      <path d="M60 128v14" />
      <path d="M112 132c10-4 22-4 32 0" />
      <path d="M146 120l18-8 18 8-18 6z" opacity="0.7" />
      <path d="M234 62h60" opacity="0.45" />
    </g>
    <circle class="scene-accent" cx="230" cy="96" r="3.5" v-if="kind === 'hall'" />
    <circle class="scene-accent" cx="196" cy="140" r="3" v-if="kind === 'bamboo'" />
    <path class="scene-accent" d="M262 148h34" v-if="kind === 'water'" />
  </svg>
</template>

<style scoped>
.scene {
  display: block;
  width: 100%;
  height: 100%;
}

.scene-ink {
  stroke: currentColor;
  stroke-width: 1.3;
  stroke-linecap: round;
  stroke-linejoin: round;
  opacity: 0.5;
}

.scene-accent {
  fill: var(--zx-brand);
  stroke: var(--zx-brand);
  stroke-width: 1.2;
  opacity: 0.9;
}
</style>
