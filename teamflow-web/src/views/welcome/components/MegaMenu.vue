<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { FEATURE_ICONS, MEGA_MENU_GROUPS, type FeatureKey } from '../content'
import WelcomeIcon from './WelcomeIcon.vue'

withDefaults(defineProps<{ active?: boolean }>(), {
  active: false,
})

const emit = defineEmits<{
  (event: 'select', feature: FeatureKey): void
}>()

const root = ref<HTMLElement | null>(null)
const trigger = ref<HTMLButtonElement | null>(null)
const panel = ref<HTMLElement | null>(null)
const open = ref(false)
let closeTimer: number | null = null
let focusTimer: number | null = null

function supportsHover(): boolean {
  if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') {
    return true
  }
  return window.matchMedia('(hover: hover) and (pointer: fine)').matches
}

function clearCloseTimer(): void {
  if (closeTimer !== null) {
    window.clearTimeout(closeTimer)
    closeTimer = null
  }
}

function closeNow(): void {
  clearCloseTimer()
  open.value = false
}

function openNow(): void {
  clearCloseTimer()
  open.value = true
}

function focusFirstItem(): void {
  void nextTick(() => {
    panel.value?.querySelector<HTMLElement>('a[href]')?.focus()
  })
}

function toggle(): void {
  if (open.value) {
    closeNow()
  } else {
    openNow()
  }
}

function onMouseEnter(): void {
  if (supportsHover()) {
    openNow()
  }
}

function onMouseLeave(): void {
  if (!supportsHover()) {
    return
  }
  clearCloseTimer()
  closeTimer = window.setTimeout(() => {
    closeTimer = null
    // 键盘焦点仍在面板内时（例如混合输入设备）保持展开
    if (panel.value?.contains(document.activeElement)) {
      return
    }
    open.value = false
  }, 160)
}

function onKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && open.value) {
    event.stopPropagation()
    closeNow()
    trigger.value?.focus()
    return
  }
  if (event.key === 'ArrowDown' && event.target === trigger.value) {
    event.preventDefault()
    openNow()
    focusFirstItem()
  }
}

function onFocusOut(event: FocusEvent): void {
  // 点击面板内不可聚焦区域时 relatedTarget 为空，此时不应收起（交给 hover / pointerdown 处理）
  if (event.relatedTarget === null) {
    return
  }
  if (focusTimer !== null) {
    window.clearTimeout(focusTimer)
  }
  focusTimer = window.setTimeout(() => {
    focusTimer = null
    if (!root.value?.contains(document.activeElement)) {
      closeNow()
    }
  }, 0)
}

function onDocumentPointerDown(event: PointerEvent): void {
  const target = event.target
  if (target instanceof Node && !root.value?.contains(target)) {
    closeNow()
  }
}

function selectItem(feature: FeatureKey): void {
  emit('select', feature)
  closeNow()
  trigger.value?.focus()
}

watch(open, (value) => {
  if (value) {
    document.addEventListener('pointerdown', onDocumentPointerDown)
  } else {
    document.removeEventListener('pointerdown', onDocumentPointerDown)
  }
})

onBeforeUnmount(() => {
  clearCloseTimer()
  if (focusTimer !== null) {
    window.clearTimeout(focusTimer)
  }
  document.removeEventListener('pointerdown', onDocumentPointerDown)
})
</script>

<template>
  <div
    ref="root"
    class="mega"
    @mouseenter="onMouseEnter"
    @mouseleave="onMouseLeave"
    @focusout="onFocusOut"
    @keydown="onKeydown"
  >
    <button
      ref="trigger"
      class="mega__trigger"
      type="button"
      :class="{ 'is-active': active, 'is-open': open }"
      aria-haspopup="true"
      :aria-expanded="open ? 'true' : 'false'"
      aria-controls="wf-mega-panel"
      @click="toggle"
    >
      核心功能
      <WelcomeIcon name="chevron-down" class="mega__chevron" />
    </button>

    <Transition name="wf-mega">
      <div
        v-show="open"
        id="wf-mega-panel"
        ref="panel"
        class="mega__panel"
        role="region"
        aria-label="核心功能导航"
        :aria-hidden="open ? 'false' : 'true'"
      >
        <div class="mega__head">
          <div>
            <p class="mega__eyebrow">Explore TeamFlow</p>
            <p class="mega__title">从规划到沉淀，一个平台完成协作闭环。</p>
          </div>
          <span class="mega__hint">点击模块查看对应演示</span>
        </div>
        <div class="mega__grid">
          <div v-for="group in MEGA_MENU_GROUPS" :key="group.feature" class="mega__group">
            <div class="mega__group-title">
              <span class="mega__group-icon">
                <WelcomeIcon :name="FEATURE_ICONS[group.feature]" />
              </span>
              <span>{{ group.title }}</span>
            </div>
            <a
              v-for="item in group.items"
              :key="item"
              class="mega__item"
              href="#features"
              @click.prevent="selectItem(group.feature)"
            >
              {{ item }}
              <WelcomeIcon name="arrow-right" class="mega__item-arrow" />
            </a>
          </div>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.mega {
  position: relative;
  display: flex;
  align-items: center;
}

.mega__trigger {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 0;
  border: 0;
  background: transparent;
  color: rgba(255, 255, 255, 0.72);
  font-family: inherit;
  font-size: 0.92rem;
  font-weight: 500;
  letter-spacing: 0.01em;
  cursor: pointer;
  transition: color 0.25s ease;
}

.mega__trigger:hover,
.mega__trigger.is-active,
.mega__trigger.is-open {
  color: #ffffff;
}

.mega__trigger::after {
  content: "";
  position: absolute;
  right: 0;
  bottom: -2px;
  left: 0;
  height: 2px;
  border-radius: 2px;
  background: linear-gradient(90deg, #818cf8, #38bdf8);
  opacity: 0.95;
  transform: scaleX(0);
  transform-origin: left;
  transition: transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.mega__trigger:hover::after,
.mega__trigger.is-active::after,
.mega__trigger.is-open::after {
  transform: scaleX(1);
}

.mega__chevron {
  width: 1em;
  height: 1em;
  opacity: 0.7;
  transition: transform 0.25s ease;
}

.mega__trigger.is-open .mega__chevron {
  transform: rotate(180deg);
}

.mega__panel {
  position: absolute;
  top: calc(100% + 18px);
  left: 50%;
  z-index: 90;
  width: min(860px, calc(100vw - 96px));
  padding: 24px 28px 26px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 20px;
  background: rgba(8, 12, 28, 0.88);
  box-shadow: 0 32px 80px -32px rgba(2, 6, 23, 0.85);
  color: #f8fafc;
  backdrop-filter: blur(22px) saturate(150%);
  transform: translateX(-50%);
}

/* 透明桥接区，保证鼠标能从触发项平滑移入面板 */
.mega__panel::before {
  content: "";
  position: absolute;
  top: -22px;
  right: 0;
  left: 0;
  height: 22px;
}

.mega__head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 24px;
  padding-bottom: 18px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}

.mega__eyebrow {
  margin: 0 0 6px;
  color: #a5b4fc;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.18em;
  text-transform: uppercase;
}

.mega__title {
  margin: 0;
  color: #f8fafc;
  font-size: 16px;
  font-weight: 600;
  letter-spacing: -0.01em;
}

.mega__hint {
  flex: none;
  color: rgba(203, 213, 225, 0.55);
  font-size: 12px;
}

.mega__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 0;
  padding-top: 18px;
}

.mega__group {
  min-width: 0;
  padding: 0 18px;
  border-left: 1px solid rgba(255, 255, 255, 0.07);
}

.mega__group:first-child {
  padding-left: 0;
  border-left: 0;
}

.mega__group:last-child {
  padding-right: 0;
}

.mega__group-title {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-bottom: 10px;
  color: #ffffff;
  font-size: 13px;
  font-weight: 600;
}

.mega__group-icon {
  display: inline-grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border: 1px solid rgba(165, 180, 252, 0.18);
  border-radius: 9px;
  background: rgba(99, 102, 241, 0.16);
  color: #c7d2fe;
  font-size: 15px;
}

.mega__item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 7px 8px;
  margin: 0 -8px;
  border-radius: 8px;
  color: rgba(226, 232, 255, 0.7);
  font-size: 13px;
  line-height: 1.45;
  text-decoration: none;
  transition: background-color 0.2s ease, color 0.2s ease;
}

.mega__item:hover,
.mega__item:focus-visible {
  background: rgba(129, 140, 248, 0.14);
  color: #ffffff;
}

.mega__item-arrow {
  width: 0.9em;
  height: 0.9em;
  opacity: 0;
  transform: translateX(-4px);
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.mega__item:hover .mega__item-arrow,
.mega__item:focus-visible .mega__item-arrow {
  opacity: 0.85;
  transform: translateX(0);
}

.wf-mega-enter-active,
.wf-mega-leave-active {
  transition:
    opacity 0.22s ease,
    transform 0.26s cubic-bezier(0.22, 1, 0.36, 1);
}

.wf-mega-enter-from,
.wf-mega-leave-to {
  opacity: 0;
  transform: translateX(-50%) translateY(-10px);
}

@media (max-width: 1023px) {
  .mega {
    display: none;
  }
}

@supports not (backdrop-filter: blur(1px)) {
  .mega__panel {
    background: rgba(8, 12, 28, 0.97);
  }
}
</style>
