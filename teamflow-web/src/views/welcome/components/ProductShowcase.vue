<script setup lang="ts">
import { computed, nextTick, ref, type Component } from 'vue'
import { FEATURES, FEATURE_ICONS, FEATURE_ORDER, type FeatureKey } from '../content'
import WelcomeIcon from './WelcomeIcon.vue'
import KanbanPreview from './previews/KanbanPreview.vue'
import KnowledgePreview from './previews/KnowledgePreview.vue'
import ProjectPreview from './previews/ProjectPreview.vue'
import RealtimePreview from './previews/RealtimePreview.vue'

const props = defineProps<{ modelValue: FeatureKey }>()
const emit = defineEmits<{
  (event: 'update:modelValue', value: FeatureKey): void
}>()

const previews: Record<FeatureKey, Component> = {
  projects: ProjectPreview,
  kanban: KanbanPreview,
  realtime: RealtimePreview,
  knowledge: KnowledgePreview,
}

const tablist = ref<HTMLElement | null>(null)
const active = computed(() => FEATURES[props.modelValue])
const activePreview = computed<Component>(() => previews[props.modelValue])
const lastIndex = FEATURE_ORDER.length - 1

function selectTab(key: FeatureKey): void {
  if (key !== props.modelValue) {
    emit('update:modelValue', key)
  }
}

function focusTab(index: number): void {
  void nextTick(() => {
    tablist.value?.querySelectorAll<HTMLButtonElement>('[role="tab"]')[index]?.focus()
  })
}

function onTabKeydown(event: KeyboardEvent, index: number): void {
  let nextIndex: number | null = null
  if (event.key === 'ArrowRight') {
    nextIndex = index === lastIndex ? 0 : index + 1
  } else if (event.key === 'ArrowLeft') {
    nextIndex = index === 0 ? lastIndex : index - 1
  } else if (event.key === 'Home') {
    nextIndex = 0
  } else if (event.key === 'End') {
    nextIndex = lastIndex
  }
  if (nextIndex === null) {
    return
  }
  event.preventDefault()
  const nextKey = FEATURE_ORDER[nextIndex]
  if (!nextKey) {
    return
  }
  emit('update:modelValue', nextKey)
  focusTab(nextIndex)
}
</script>

<template>
  <section id="features" class="wf-section wf-anchor wf-showcase" aria-labelledby="wf-showcase-title">
    <div class="wf-showcase__decor" aria-hidden="true">
      <span class="wf-showcase__orb wf-showcase__orb--one" data-parallax="72"></span>
      <span class="wf-showcase__orb wf-showcase__orb--two" data-parallax="46"></span>
    </div>

    <div class="wf-container">
      <div class="wf-section-head wf-section-head--center" data-reveal>
        <p class="wf-eyebrow">Product Showcase</p>
        <h2 id="wf-showcase-title" class="wf-h2">让每一步协作都清晰可见。</h2>
        <p class="wf-lead">
          切换功能模块，查看 TeamFlow 在真实工作场景中的界面结构与操作路径。
        </p>
      </div>

      <div
        ref="tablist"
        class="wf-showcase__tabs"
        role="tablist"
        aria-label="核心功能演示"
        data-reveal
      >
        <button
          v-for="(key, index) in FEATURE_ORDER"
          :id="`wf-feature-tab-${key}`"
          :key="key"
          class="wf-showcase__tab"
          :class="{ 'is-active': modelValue === key }"
          type="button"
          role="tab"
          :aria-selected="modelValue === key ? 'true' : 'false'"
          aria-controls="wf-feature-panel"
          :tabindex="modelValue === key ? 0 : -1"
          @click="selectTab(key)"
          @keydown="onTabKeydown($event, index)"
        >
          <WelcomeIcon :name="FEATURE_ICONS[key]" />
          <span>{{ FEATURES[key].tab }}</span>
        </button>
      </div>

      <div class="wf-showcase__panel-wrap" data-parallax="16">
        <Transition name="wf-swap" mode="out-in">
          <div
            id="wf-feature-panel"
            :key="modelValue"
            class="wf-showcase__panel"
            role="tabpanel"
            :aria-labelledby="`wf-feature-tab-${modelValue}`"
            tabindex="0"
          >
            <div class="wf-showcase__info">
              <p class="wf-showcase__kicker">
                <span>{{ active.tab }}</span>
                <span class="wf-showcase__index">{{ active.index }} / 04</span>
              </p>
              <h3 class="wf-showcase__title">{{ active.title }}</h3>
              <p class="wf-showcase__desc">{{ active.description }}</p>
              <ul class="wf-showcase__points">
                <li v-for="point in active.points" :key="point">
                  <span class="wf-showcase__check"><WelcomeIcon name="check" /></span>
                  <span>{{ point }}</span>
                </li>
              </ul>
            </div>

            <div class="wf-showcase__visual" aria-hidden="true">
              <div class="wf-showcase__stage">
                <component :is="activePreview" />
              </div>
            </div>
          </div>
        </Transition>
      </div>
    </div>
  </section>
</template>

<style scoped>
.wf-showcase {
  overflow: hidden;
  background: linear-gradient(180deg, #f6f7fb 0%, #eef2fa 100%);
}

.wf-showcase__decor {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}

.wf-showcase__orb {
  position: absolute;
  border-radius: 50%;
}

.wf-showcase__orb--one {
  top: 8%;
  left: -14%;
  width: min(520px, 46vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 50% 50%, rgba(99, 102, 241, 0.16), transparent 68%);
}

.wf-showcase__orb--two {
  right: -12%;
  bottom: -8%;
  width: min(620px, 52vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 50% 50%, rgba(56, 189, 248, 0.14), transparent 68%);
}

.wf-showcase .wf-container {
  position: relative;
  z-index: 1;
}

.wf-showcase__tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  width: fit-content;
  max-width: 100%;
  padding: 6px;
  margin: 0 auto 32px;
  border: 1px solid var(--wf-line);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  box-shadow: 0 12px 32px -28px rgba(15, 23, 42, 0.4);
  backdrop-filter: blur(10px);
}

.wf-showcase__tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 11px 18px;
  border: 0;
  border-radius: 999px;
  background: transparent;
  color: #5d6b82;
  font-family: inherit;
  font-size: 0.88rem;
  font-weight: 600;
  line-height: 1.3;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color 0.3s ease,
    color 0.3s ease,
    box-shadow 0.3s ease;
}

.wf-showcase__tab .wf-icon {
  width: 1.2em;
  height: 1.2em;
}

.wf-showcase__tab:hover {
  background: rgba(79, 70, 229, 0.06);
  color: var(--wf-ink);
}

.wf-showcase__tab.is-active {
  color: #ffffff;
  background: linear-gradient(135deg, #4f46e5 0%, #2f6fed 72%, #38bdf8 100%);
  box-shadow: 0 12px 26px -14px rgba(79, 70, 229, 0.65);
}

.wf-showcase__panel-wrap {
  position: relative;
}

.wf-showcase__panel {
  display: grid;
  grid-template-columns: minmax(0, 0.78fr) minmax(0, 1.22fr);
  gap: clamp(24px, 4vw, 46px);
  align-items: center;
  min-height: 520px;
  padding: clamp(22px, 3.2vw, 38px);
  border: 1px solid rgba(15, 23, 42, 0.06);
  border-radius: 28px;
  background: #ffffff;
  box-shadow: 0 36px 90px -60px rgba(15, 23, 42, 0.3);
}

.wf-showcase__info {
  min-width: 0;
}

.wf-showcase__kicker {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 16px;
  color: var(--wf-indigo);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.1em;
  line-height: 1.4;
  text-transform: uppercase;
}

.wf-showcase__index {
  margin-left: auto;
  color: #94a3b8;
  font-weight: 600;
  letter-spacing: 0.12em;
}

.wf-showcase__title {
  margin: 0 0 14px;
  color: var(--wf-ink);
  font-size: clamp(1.45rem, 2.1vw, 2rem);
  font-weight: 800;
  letter-spacing: -0.03em;
  line-height: 1.28;
  text-wrap: balance;
}

.wf-showcase__desc {
  margin: 0 0 22px;
  color: var(--wf-muted);
  font-size: 0.95rem;
  line-height: 1.8;
}

.wf-showcase__points {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.wf-showcase__points li {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  color: #475569;
  font-size: 0.88rem;
  line-height: 1.65;
}

.wf-showcase__check {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 20px;
  height: 20px;
  margin-top: 1px;
  border-radius: 50%;
  background: #eef2ff;
  color: var(--wf-indigo);
  font-size: 12px;
}

.wf-showcase__visual {
  min-width: 0;
}

.wf-showcase__stage {
  position: relative;
  padding: clamp(14px, 2vw, 26px);
  overflow: hidden;
  border-radius: 22px;
  background:
    radial-gradient(circle at 18% 18%, rgba(129, 140, 248, 0.22), transparent 45%),
    radial-gradient(circle at 82% 82%, rgba(56, 189, 248, 0.2), transparent 45%),
    #eef2ff;
}

.wf-showcase__stage::before {
  content: "";
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(79, 70, 229, 0.06) 1px, transparent 1px),
    linear-gradient(90deg, rgba(79, 70, 229, 0.06) 1px, transparent 1px);
  background-size: 28px 28px;
  -webkit-mask-image: radial-gradient(ellipse at center, #000000 10%, transparent 78%);
  mask-image: radial-gradient(ellipse at center, #000000 10%, transparent 78%);
  pointer-events: none;
}

.wf-swap-enter-active,
.wf-swap-leave-active {
  transition:
    opacity 0.22s ease,
    transform 0.26s cubic-bezier(0.22, 1, 0.36, 1);
}

.wf-swap-enter-from {
  opacity: 0;
  transform: translateY(10px);
}

.wf-swap-leave-to {
  opacity: 0;
  transform: translateY(-8px);
}

@media (max-width: 960px) {
  .wf-showcase__panel {
    grid-template-columns: minmax(0, 1fr);
    min-height: 0;
  }

  .wf-showcase__info {
    max-width: 640px;
  }
}

@media (max-width: 640px) {
  .wf-showcase__tabs {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    width: 100%;
    border-radius: 22px;
  }

  .wf-showcase__tab {
    padding: 11px 10px;
    font-size: 0.82rem;
  }

  .wf-showcase__panel {
    padding: 16px;
    border-radius: 22px;
  }

  .wf-showcase__stage {
    padding: 10px;
    border-radius: 16px;
  }
}
</style>
