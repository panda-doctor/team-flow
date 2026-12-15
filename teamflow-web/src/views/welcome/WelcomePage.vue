<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { useActiveSection } from '@/composables/useActiveSection'
import { useEntranceAnimation } from '@/composables/useEntranceAnimation'
import { useParallax } from '@/composables/useParallax'
import { useWelcomeIntro } from '@/composables/useWelcomeIntro'
import { scrollToSection } from '@/utils/scroll'
import type { FeatureKey } from './content'
import BrandLogo from './components/BrandLogo.vue'
import FeatureSection from './components/FeatureSection.vue'
import HeroSection from './components/HeroSection.vue'
import ProductShowcase from './components/ProductShowcase.vue'
import SecuritySection from './components/SecuritySection.vue'
import UsageGuide from './components/UsageGuide.vue'
import WelcomeFooter from './components/WelcomeFooter.vue'
import WelcomeNavbar from './components/WelcomeNavbar.vue'
import './welcome.css'

const pageRef = ref<HTMLElement | null>(null)
const activeFeature = ref<FeatureKey>('projects')
const activeSection = useActiveSection(['top', 'product', 'features', 'guide', 'security'])
const { overlayVisible, heroReady, skipIntro } = useWelcomeIntro()

useEntranceAnimation(pageRef)
useParallax(pageRef)

let previousTitle = ''

onMounted(() => {
  previousTitle = document.title
  document.title = 'TeamFlow — 让团队协作更加简单'
})

onBeforeUnmount(() => {
  document.title = previousTitle
})

function onFeatureSelect(feature: FeatureKey): void {
  activeFeature.value = feature
  void nextTick(() => {
    scrollToSection('features')
  })
}
</script>

<template>
  <div ref="pageRef" class="wf-page">
    <a class="wf-skip" href="#main-content">跳到主要内容</a>

    <WelcomeNavbar
      :ready="heroReady"
      :active-section="activeSection"
      @select-feature="onFeatureSelect"
    />

    <main id="main-content" tabindex="-1">
      <HeroSection :revealed="heroReady" />
      <FeatureSection />
      <ProductShowcase v-model="activeFeature" />
      <UsageGuide />
      <SecuritySection />
    </main>

    <WelcomeFooter />

    <Teleport to="body">
      <Transition name="wf-intro">
        <div v-if="overlayVisible" class="wf-intro" aria-hidden="true" @click="skipIntro">
          <div class="wf-intro__glow"></div>
          <div class="wf-intro__grid"></div>
          <div class="wf-intro__ring wf-intro__ring--one"></div>
          <div class="wf-intro__ring wf-intro__ring--two"></div>
          <div class="wf-intro__brand">
            <div class="wf-intro__mark">
              <BrandLogo :size="76" :show-text="false" />
            </div>
            <span class="wf-intro__name">TeamFlow</span>
            <span class="wf-intro__tagline">让团队协作，流畅而有序。</span>
          </div>
          <span class="wf-intro__skip">点击任意位置跳过</span>
        </div>
      </Transition>
    </Teleport>
  </div>
</template>

<style scoped>
.wf-intro {
  position: fixed;
  inset: 0;
  z-index: 1000;
  display: grid;
  place-items: center;
  overflow: hidden;
  background: #050814;
  color: #ffffff;
  cursor: pointer;
}

.wf-intro-leave-active {
  pointer-events: none;
  transition: opacity 0.62s ease, transform 0.62s ease;
}

.wf-intro-leave-to {
  opacity: 0;
  transform: scale(1.015);
}

.wf-intro__glow {
  position: absolute;
  inset: -25%;
  background:
    radial-gradient(circle at 50% 44%, rgba(99, 102, 241, 0.38), transparent 34%),
    radial-gradient(circle at 62% 62%, rgba(56, 189, 248, 0.16), transparent 38%),
    radial-gradient(circle at 32% 68%, rgba(124, 58, 237, 0.18), transparent 40%);
  animation: wf-intro-glow 1.5s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.wf-intro__grid {
  position: absolute;
  inset: -12%;
  background-image:
    linear-gradient(rgba(148, 163, 184, 0.06) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.06) 1px, transparent 1px);
  background-size: 64px 64px;
  opacity: 0.7;
  -webkit-mask-image: radial-gradient(ellipse at center, #000000 4%, transparent 70%);
  mask-image: radial-gradient(ellipse at center, #000000 4%, transparent 70%);
  animation: wf-intro-grid 1.8s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.wf-intro__ring {
  position: absolute;
  border: 1px solid rgba(165, 180, 252, 0.14);
  border-radius: 50%;
}

.wf-intro__ring--one {
  top: 8%;
  left: 6%;
  width: min(460px, 44vw);
  aspect-ratio: 1;
  animation: wf-intro-drift-one 2.3s ease-in-out both;
}

.wf-intro__ring--two {
  right: 4%;
  bottom: 4%;
  width: min(360px, 36vw);
  aspect-ratio: 1;
  border-color: rgba(56, 189, 248, 0.14);
  animation: wf-intro-drift-two 2.3s ease-in-out both;
}

.wf-intro__brand {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 18px;
  padding: 24px;
  text-align: center;
}

.wf-intro__mark {
  display: flex;
  animation: wf-intro-mark 0.85s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.wf-intro__name {
  font-family: var(--wf-font-display, "Segoe UI", "PingFang SC", "Microsoft YaHei", sans-serif);
  font-size: clamp(2.3rem, 6vw, 3.6rem);
  font-weight: 800;
  letter-spacing: 0.02em;
  line-height: 1;
  animation: wf-intro-rise 0.7s cubic-bezier(0.22, 1, 0.36, 1) 0.25s both;
}

.wf-intro__tagline {
  color: rgba(203, 213, 246, 0.62);
  font-size: 13px;
  letter-spacing: 0.12em;
  line-height: 1.6;
  animation: wf-intro-rise 0.7s cubic-bezier(0.22, 1, 0.36, 1) 0.42s both;
}

.wf-intro__skip {
  position: absolute;
  bottom: 34px;
  left: 50%;
  z-index: 1;
  color: rgba(203, 213, 246, 0.4);
  font-size: 11px;
  letter-spacing: 0.08em;
  white-space: nowrap;
  transform: translateX(-50%);
  animation: wf-intro-fade 0.6s ease 0.8s both;
}

@keyframes wf-intro-mark {
  from {
    opacity: 0;
    filter: blur(14px);
    transform: scale(0.9);
  }
  to {
    opacity: 1;
    filter: blur(0);
    transform: scale(1);
  }
}

@keyframes wf-intro-rise {
  from {
    opacity: 0;
    transform: translate3d(0, 12px, 0);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

@keyframes wf-intro-fade {
  from {
    opacity: 0;
  }
  to {
    opacity: 1;
  }
}

@keyframes wf-intro-glow {
  from {
    opacity: 0;
    transform: scale(0.86);
  }
  to {
    opacity: 1;
    transform: scale(1);
  }
}

@keyframes wf-intro-grid {
  from {
    opacity: 0;
    transform: scale(1.05);
  }
  to {
    opacity: 0.7;
    transform: scale(1);
  }
}

@keyframes wf-intro-drift-one {
  from {
    opacity: 0;
    transform: translate3d(-12px, 10px, 0);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

@keyframes wf-intro-drift-two {
  from {
    opacity: 0;
    transform: translate3d(12px, -10px, 0);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

@media (prefers-reduced-motion: reduce) {
  .wf-intro {
    display: none;
  }
}
</style>
