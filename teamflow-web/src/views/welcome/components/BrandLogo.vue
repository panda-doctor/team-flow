<script setup lang="ts">
withDefaults(defineProps<{
  size?: number
  showText?: boolean
}>(), {
  size: 32,
  showText: true,
})
</script>

<template>
  <span class="wf-brand" :style="`--wf-brand-size:${size}px`">
    <span class="wf-brand__mark" aria-hidden="true">
      <svg viewBox="0 0 32 32" fill="none" aria-hidden="true" focusable="false">
        <path
          d="M8 10h16M8 16h11M8 22h7"
          stroke="#ffffff"
          stroke-width="2.8"
          stroke-linecap="round"
        />
      </svg>
    </span>
    <span v-if="showText" class="wf-brand__text">TeamFlow</span>
  </span>
</template>

<style scoped>
.wf-brand {
  display: inline-flex;
  align-items: center;
  gap: 0.55em;
  font-size: calc(var(--wf-brand-size, 32px) * 0.58);
  line-height: 1;
  color: inherit;
  white-space: nowrap;
}

.wf-brand__mark {
  display: inline-grid;
  place-items: center;
  width: var(--wf-brand-size, 32px);
  height: var(--wf-brand-size, 32px);
  border-radius: 29%;
  background: linear-gradient(140deg, #8b8dff 0%, #5b5bf2 36%, #2f6fed 68%, #38bdf8 100%);
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.36),
    0 8px 20px -8px rgba(79, 70, 229, 0.7);
  flex: none;
}

.wf-brand__mark svg {
  width: 72%;
  height: 72%;
}

.wf-brand__text {
  font-weight: 700;
  letter-spacing: -0.02em;
}
</style>
