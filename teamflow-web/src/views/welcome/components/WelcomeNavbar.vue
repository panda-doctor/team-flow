<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { scrollToSection, scrollToTop } from '@/utils/scroll'
import { MEGA_MENU_GROUPS, type FeatureKey } from '../content'
import BrandLogo from './BrandLogo.vue'
import MegaMenu from './MegaMenu.vue'
import WelcomeIcon from './WelcomeIcon.vue'

withDefaults(defineProps<{
  ready?: boolean
  activeSection?: string | null
}>(), {
  ready: true,
  activeSection: null,
})

const emit = defineEmits<{
  (event: 'select-feature', feature: FeatureKey): void
}>()

const auth = useAuthStore()
const scrolled = ref(false)
const mobileOpen = ref(false)
const mobileFeatureOpen = ref(false)
const toggleButton = ref<HTMLButtonElement | null>(null)
const mobilePanel = ref<HTMLElement | null>(null)
let scrollFrame = 0
let previousBodyOverflow = ''
let bodyLocked = false

const startTarget = computed(() => (auth.isAuthenticated
  ? { name: 'workspaces' }
  : { name: 'register' }))

function updateScrolled(): void {
  scrollFrame = 0
  scrolled.value = window.scrollY > 24
}

function onScroll(): void {
  if (scrollFrame !== 0) {
    return
  }
  scrollFrame = window.requestAnimationFrame(updateScrolled)
}

function setBodyLock(locked: boolean): void {
  if (typeof document === 'undefined') {
    return
  }
  if (locked && !bodyLocked) {
    previousBodyOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    bodyLocked = true
  } else if (!locked && bodyLocked) {
    document.body.style.overflow = previousBodyOverflow
    bodyLocked = false
  }
}

watch(mobileOpen, (open) => {
  setBodyLock(open)
})

function closeMobile(returnFocus = false): void {
  if (!mobileOpen.value) {
    return
  }
  mobileOpen.value = false
  mobileFeatureOpen.value = false
  // 同步解除滚动锁，确保随后的锚点滚动不会被 overflow: hidden 延迟
  setBodyLock(false)
  if (returnFocus) {
    void nextTick(() => toggleButton.value?.focus())
  }
}

function toggleMobile(): void {
  if (mobileOpen.value) {
    closeMobile(true)
    return
  }
  mobileFeatureOpen.value = false
  mobileOpen.value = true
  void nextTick(() => {
    mobilePanel.value?.querySelector<HTMLElement>('a[href], button')?.focus()
  })
}

function onWindowKeydown(event: KeyboardEvent): void {
  if (event.key === 'Escape' && mobileOpen.value) {
    closeMobile(true)
  }
}

function onResize(): void {
  if (window.innerWidth >= 1024 && mobileOpen.value) {
    closeMobile()
  }
}

function onBrandClick(): void {
  closeMobile()
  scrollToTop()
}

function onMobileLink(id: string): void {
  closeMobile()
  scrollToSection(id)
}

function onMobileFeature(feature: FeatureKey): void {
  closeMobile()
  emit('select-feature', feature)
}

function onMenuFeature(feature: FeatureKey): void {
  emit('select-feature', feature)
}

onMounted(() => {
  updateScrolled()
  window.addEventListener('scroll', onScroll, { passive: true })
  window.addEventListener('resize', onResize)
  window.addEventListener('keydown', onWindowKeydown)
})

onBeforeUnmount(() => {
  window.removeEventListener('scroll', onScroll)
  window.removeEventListener('resize', onResize)
  window.removeEventListener('keydown', onWindowKeydown)
  if (scrollFrame !== 0) {
    window.cancelAnimationFrame(scrollFrame)
  }
  setBodyLock(false)
})
</script>

<template>
  <div class="wf-nav-root">
    <header
      class="wf-nav"
      :class="{ 'is-scrolled': scrolled, 'is-ready': ready }"
      :inert="ready ? undefined : true"
      :aria-hidden="ready ? undefined : 'true'"
    >
      <div class="wf-nav__inner">
        <a class="wf-nav__brand" href="#top" aria-label="TeamFlow 首页" @click.prevent="onBrandClick">
          <BrandLogo :size="32" />
        </a>

        <nav class="wf-nav__links" aria-label="页面导航">
          <a
            class="wf-nav__link"
            :class="{ 'is-active': activeSection === 'product' }"
            href="#product"
            @click.prevent="scrollToSection('product')"
          >
            产品介绍
          </a>
          <MegaMenu :active="activeSection === 'features'" @select="onMenuFeature" />
          <a
            class="wf-nav__link"
            :class="{ 'is-active': activeSection === 'guide' }"
            href="#guide"
            @click.prevent="scrollToSection('guide')"
          >
            使用指南
          </a>
          <a
            class="wf-nav__link"
            :class="{ 'is-active': activeSection === 'security' }"
            href="#security"
            @click.prevent="scrollToSection('security')"
          >
            技术优势
          </a>
        </nav>

        <div class="wf-nav__actions">
          <template v-if="auth.isAuthenticated">
            <RouterLink class="wf-btn wf-btn--primary wf-btn--nav" :to="{ name: 'workspaces' }">
              返回工作区
            </RouterLink>
          </template>
          <template v-else>
            <RouterLink class="wf-nav__login" :to="{ name: 'login' }">登录</RouterLink>
            <RouterLink class="wf-btn wf-btn--primary wf-btn--nav" :to="startTarget">
              免费开始使用
            </RouterLink>
          </template>
        </div>

        <button
          ref="toggleButton"
          class="wf-nav__toggle"
          type="button"
          :aria-label="mobileOpen ? '关闭导航菜单' : '打开导航菜单'"
          :aria-expanded="mobileOpen ? 'true' : 'false'"
          aria-controls="wf-mobile-menu"
          @click="toggleMobile"
        >
          <WelcomeIcon :name="mobileOpen ? 'close' : 'menu'" />
        </button>
      </div>
    </header>

    <Transition name="wf-mobile">
      <div v-if="mobileOpen" class="wf-mobile">
        <div class="wf-mobile__backdrop" aria-hidden="true" @click="closeMobile(true)"></div>
        <div id="wf-mobile-menu" ref="mobilePanel" class="wf-mobile__panel">
          <nav class="wf-mobile__nav" aria-label="移动端导航">
            <a class="wf-mobile__link" href="#product" @click.prevent="onMobileLink('product')">产品介绍</a>
            <button
              class="wf-mobile__link wf-mobile__link--toggle"
              type="button"
              :aria-expanded="mobileFeatureOpen ? 'true' : 'false'"
              aria-controls="wf-mobile-features"
              @click="mobileFeatureOpen = !mobileFeatureOpen"
            >
              <span>核心功能</span>
              <WelcomeIcon
                name="chevron-down"
                class="wf-mobile__chevron"
                :class="{ 'is-open': mobileFeatureOpen }"
              />
            </button>
            <Transition name="wf-accordion">
              <div v-if="mobileFeatureOpen" id="wf-mobile-features" class="wf-mobile__features">
                <div v-for="group in MEGA_MENU_GROUPS" :key="group.feature" class="wf-mobile__group">
                  <p class="wf-mobile__group-title">{{ group.title }}</p>
                  <a
                    v-for="item in group.items"
                    :key="item"
                    class="wf-mobile__feature"
                    href="#features"
                    @click.prevent="onMobileFeature(group.feature)"
                  >
                    {{ item }}
                    <WelcomeIcon name="arrow-right" />
                  </a>
                </div>
              </div>
            </Transition>
            <a class="wf-mobile__link" href="#guide" @click.prevent="onMobileLink('guide')">使用指南</a>
            <a class="wf-mobile__link" href="#security" @click.prevent="onMobileLink('security')">技术优势</a>
          </nav>
          <div class="wf-mobile__actions">
            <template v-if="auth.isAuthenticated">
              <p class="wf-mobile__user">当前账号：{{ auth.currentUser?.displayName }}</p>
              <RouterLink
                class="wf-btn wf-btn--primary"
                :to="{ name: 'workspaces' }"
                @click="closeMobile()"
              >
                返回工作区
              </RouterLink>
            </template>
            <template v-else>
              <RouterLink class="wf-btn wf-btn--ghost" :to="{ name: 'login' }" @click="closeMobile()">
                登录
              </RouterLink>
              <RouterLink class="wf-btn wf-btn--primary" :to="startTarget" @click="closeMobile()">
                免费开始使用
              </RouterLink>
            </template>
          </div>
        </div>
      </div>
    </Transition>
  </div>
</template>

<style scoped>
.wf-nav-root {
  position: relative;
  z-index: 80;
}

.wf-nav {
  position: fixed;
  top: 0;
  right: 0;
  left: 0;
  z-index: 80;
  padding: 16px 24px;
  opacity: 0;
  transition: opacity 0.6s ease 0.05s;
}

.wf-nav.is-ready {
  opacity: 1;
}

.wf-nav__inner {
  display: grid;
  grid-template-columns: 1fr auto 1fr;
  align-items: center;
  gap: 24px;
  width: 100%;
  max-width: 1240px;
  height: 64px;
  padding: 0 6px;
  margin: 0 auto;
  border: 1px solid transparent;
  border-radius: 18px;
  transition:
    padding 0.35s ease,
    background-color 0.35s ease,
    border-color 0.35s ease,
    box-shadow 0.35s ease;
}

.wf-nav.is-scrolled .wf-nav__inner {
  padding: 0 18px;
  border-color: rgba(255, 255, 255, 0.1);
  background: rgba(7, 12, 28, 0.74);
  box-shadow: 0 18px 40px -24px rgba(2, 6, 23, 0.85);
  backdrop-filter: blur(18px) saturate(140%);
}

.wf-nav__brand {
  display: inline-flex;
  justify-self: start;
  align-items: center;
  border-radius: 12px;
  color: #ffffff;
  text-decoration: none;
}

.wf-nav__links {
  display: flex;
  align-items: center;
  gap: clamp(18px, 2.4vw, 34px);
}

.wf-nav__link {
  position: relative;
  padding: 6px 0;
  color: rgba(255, 255, 255, 0.72);
  font-size: 0.92rem;
  font-weight: 500;
  letter-spacing: 0.01em;
  text-decoration: none;
  white-space: nowrap;
  transition: color 0.25s ease;
}

.wf-nav__link:hover,
.wf-nav__link.is-active {
  color: #ffffff;
}

.wf-nav__link::after {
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

.wf-nav__link:hover::after,
.wf-nav__link.is-active::after {
  transform: scaleX(1);
}

.wf-nav__actions {
  display: flex;
  justify-self: end;
  align-items: center;
  gap: 16px;
}

.wf-nav__login {
  padding: 6px 0;
  color: rgba(255, 255, 255, 0.78);
  font-size: 0.9rem;
  text-decoration: none;
  transition: color 0.25s ease;
}

.wf-nav__login:hover {
  color: #ffffff;
}

.wf-nav__toggle {
  display: none;
  justify-self: end;
  place-items: center;
  width: 42px;
  height: 42px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 13px;
  background: rgba(255, 255, 255, 0.07);
  color: #ffffff;
  font-size: 20px;
  cursor: pointer;
  backdrop-filter: blur(12px);
  transition: background-color 0.25s ease;
}

.wf-nav__toggle:hover {
  background: rgba(255, 255, 255, 0.13);
}

.wf-mobile {
  position: fixed;
  inset: 0;
  z-index: 75;
}

.wf-mobile__backdrop {
  position: absolute;
  inset: 0;
  background: rgba(2, 6, 23, 0.58);
  backdrop-filter: blur(3px);
}

.wf-mobile__panel {
  position: absolute;
  top: 80px;
  right: 16px;
  left: 16px;
  max-height: calc(100dvh - 96px);
  padding: 14px 16px 18px;
  overflow-y: auto;
  border: 1px solid rgba(255, 255, 255, 0.12);
  border-radius: 20px;
  background: rgba(8, 12, 28, 0.95);
  box-shadow: 0 30px 70px -24px rgba(2, 6, 23, 0.85);
  color: #e2e8f0;
  backdrop-filter: blur(22px);
}

.wf-mobile__nav {
  display: flex;
  flex-direction: column;
}

.wf-mobile__link {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 13px 4px;
  border: 0;
  border-bottom: 1px solid rgba(255, 255, 255, 0.07);
  background: transparent;
  color: rgba(255, 255, 255, 0.86);
  font-family: inherit;
  font-size: 15px;
  font-weight: 500;
  text-align: left;
  text-decoration: none;
  cursor: pointer;
  transition: color 0.2s ease;
}

.wf-mobile__link:hover {
  color: #ffffff;
}

.wf-mobile__chevron {
  width: 1.1em;
  height: 1.1em;
  transition: transform 0.25s ease;
}

.wf-mobile__chevron.is-open {
  transform: rotate(180deg);
}

.wf-mobile__features {
  display: grid;
  gap: 12px;
  padding: 12px 0 8px;
}

.wf-mobile__group-title {
  margin: 0 0 3px;
  color: #a5b4fc;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.wf-mobile__feature {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 7px 10px;
  border-radius: 9px;
  color: rgba(226, 232, 255, 0.74);
  font-size: 13px;
  text-decoration: none;
  transition: background-color 0.2s ease, color 0.2s ease;
}

.wf-mobile__feature:hover {
  background: rgba(129, 140, 248, 0.12);
  color: #ffffff;
}

.wf-mobile__actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-top: 16px;
}

.wf-mobile__actions .wf-btn {
  width: 100%;
}

.wf-mobile__user {
  margin: 0;
  color: rgba(203, 213, 225, 0.65);
  font-size: 12px;
}

.wf-mobile-enter-active,
.wf-mobile-leave-active {
  transition: opacity 0.25s ease;
}

.wf-mobile-enter-from,
.wf-mobile-leave-to {
  opacity: 0;
}

.wf-mobile-enter-active .wf-mobile__panel,
.wf-mobile-leave-active .wf-mobile__panel {
  transition: transform 0.28s cubic-bezier(0.22, 1, 0.36, 1);
}

.wf-mobile-enter-from .wf-mobile__panel,
.wf-mobile-leave-to .wf-mobile__panel {
  transform: translateY(-10px);
}

.wf-accordion-enter-active,
.wf-accordion-leave-active {
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.wf-accordion-enter-from,
.wf-accordion-leave-to {
  opacity: 0;
  transform: translateY(-6px);
}

@media (max-width: 1023px) {
  .wf-nav__links,
  .wf-nav__actions {
    display: none;
  }

  .wf-nav__inner {
    grid-template-columns: 1fr auto;
    gap: 12px;
    height: 56px;
  }

  .wf-nav__toggle {
    display: inline-grid;
  }
}

@media (max-width: 640px) {
  .wf-nav {
    padding: 12px 16px;
  }

  .wf-nav.is-scrolled .wf-nav__inner {
    padding: 0 14px;
  }

  .wf-mobile__panel {
    top: 76px;
    max-height: calc(100dvh - 92px);
  }
}

@supports not (backdrop-filter: blur(1px)) {
  .wf-nav.is-scrolled .wf-nav__inner,
  .wf-mobile__panel {
    background: rgba(7, 12, 28, 0.97);
  }
}
</style>
