<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { GUIDE_STEPS } from '../content'
import GuideThumbnail from './GuideThumbnail.vue'

const activeStep = ref(0)
const stepsList = ref<HTMLElement | null>(null)
let observer: IntersectionObserver | null = null

const activeStepData = computed(() => GUIDE_STEPS[activeStep.value] ?? GUIDE_STEPS[0]!)
const progressPercent = computed(() => ((activeStep.value + 1) / GUIDE_STEPS.length) * 100)

onMounted(() => {
  void nextTick(() => {
    if (typeof IntersectionObserver === 'undefined' || !stepsList.value) {
      return
    }
    observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (!entry.isIntersecting) {
          return
        }
        const index = Number((entry.target as HTMLElement).dataset.stepIndex)
        if (Number.isInteger(index) && index >= 0 && index < GUIDE_STEPS.length) {
          activeStep.value = index
        }
      })
    }, { rootMargin: '-42% 0px -48% 0px', threshold: 0 })
    stepsList.value.querySelectorAll<HTMLElement>('.wf-guide__step').forEach((step) => {
      observer?.observe(step)
    })
  })
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
})
</script>

<template>
  <section id="guide" class="wf-section wf-anchor wf-guide" aria-labelledby="wf-guide-title">
    <div class="wf-container">
      <div class="wf-section-head" data-reveal>
        <p class="wf-eyebrow">Get Started</p>
        <h2 id="wf-guide-title" class="wf-h2">从创建工作区开始，快速开启团队协作。</h2>
        <p class="wf-lead">
          六个步骤覆盖从搭好工作区到沉淀知识的关键路径，和 TeamFlow 的实际操作流程一一对应。
        </p>
      </div>

      <div class="wf-guide__layout">
        <aside class="wf-guide__aside" data-reveal>
          <p class="wf-guide__aside-label">当前步骤</p>
          <div class="wf-guide__count">
            <span class="wf-guide__current-num">{{ activeStepData.kicker.slice(-2) }}</span>
            <span class="wf-guide__total">/ 06</span>
          </div>
          <h3 class="wf-guide__current-title">{{ activeStepData.title }}</h3>
          <p class="wf-guide__current-desc">{{ activeStepData.description }}</p>
          <div
            class="wf-guide__progress"
            role="progressbar"
            aria-label="使用指南进度"
            :aria-valuenow="activeStep + 1"
            aria-valuemin="1"
            :aria-valuemax="GUIDE_STEPS.length"
          >
            <span :style="{ width: `${progressPercent}%` }"></span>
          </div>
          <ol class="wf-guide__dots" aria-hidden="true">
            <li
              v-for="(step, index) in GUIDE_STEPS"
              :key="step.kicker"
              :class="{ 'is-done': index <= activeStep }"
            ></li>
          </ol>
          <p class="wf-guide__hint">向下滚动，查看每一步在 TeamFlow 中的实际操作。</p>
        </aside>

        <ol ref="stepsList" class="wf-guide__steps">
          <li
            v-for="(step, index) in GUIDE_STEPS"
            :key="step.kicker"
            class="wf-guide__step"
            :class="{ 'is-active': index === activeStep, 'is-done': index < activeStep }"
            :data-step-index="index"
            :aria-current="index === activeStep ? 'step' : undefined"
            data-reveal
          >
            <div class="wf-guide__marker">{{ step.kicker.slice(-2) }}</div>
            <div class="wf-guide__content">
              <p class="wf-guide__kicker">{{ step.kicker }}</p>
              <h3 class="wf-guide__step-title">{{ step.title }}</h3>
              <p class="wf-guide__step-desc">{{ step.description }}</p>
            </div>
            <div class="wf-guide__visual">
              <GuideThumbnail :kind="step.thumbnail" />
            </div>
          </li>
        </ol>
      </div>
    </div>
  </section>
</template>

<style scoped>
.wf-guide {
  background: #ffffff;
}

.wf-guide__layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: clamp(32px, 5vw, 72px);
  align-items: start;
}

.wf-guide__aside {
  position: sticky;
  top: 116px;
  padding: 26px;
  border: 1px solid var(--wf-line);
  border-radius: 22px;
  background: linear-gradient(180deg, #fbfcff 0%, #f4f6ff 100%);
}

.wf-guide__aside-label {
  margin: 0 0 10px;
  color: var(--wf-muted);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.1em;
  text-transform: uppercase;
}

.wf-guide__count {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.wf-guide__current-num {
  color: var(--wf-ink);
  font-size: 56px;
  font-weight: 800;
  letter-spacing: -0.05em;
  line-height: 1;
  font-variant-numeric: tabular-nums;
}

.wf-guide__total {
  color: #94a3b8;
  font-size: 14px;
  font-weight: 600;
}

.wf-guide__current-title {
  margin: 12px 0 8px;
  color: var(--wf-ink);
  font-size: 1.15rem;
  font-weight: 700;
  line-height: 1.4;
}

.wf-guide__current-desc {
  margin: 0 0 20px;
  color: var(--wf-muted);
  font-size: 0.88rem;
  line-height: 1.75;
}

.wf-guide__progress {
  height: 5px;
  overflow: hidden;
  border-radius: 99px;
  background: #e8ecf6;
}

.wf-guide__progress span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #6366f1, #38bdf8);
  transition: width 0.4s cubic-bezier(0.22, 1, 0.36, 1);
}

.wf-guide__dots {
  display: flex;
  gap: 6px;
  padding: 0;
  margin: 14px 0 0;
  list-style: none;
}

.wf-guide__dots li {
  width: 100%;
  height: 4px;
  border-radius: 99px;
  background: #e5eaf3;
  transition: background-color 0.3s ease;
}

.wf-guide__dots li.is-done {
  background: #a5b4fc;
}

.wf-guide__hint {
  margin: 18px 0 0;
  color: #94a3b8;
  font-size: 12px;
  line-height: 1.65;
}

.wf-guide__steps {
  position: relative;
  display: flex;
  flex-direction: column;
  padding: 0;
  margin: 0;
  list-style: none;
}

.wf-guide__steps::before {
  content: "";
  position: absolute;
  top: 34px;
  bottom: 34px;
  left: 20px;
  width: 1px;
  background: linear-gradient(180deg, #e2e8f4, #edf1f8);
}

.wf-guide__step {
  position: relative;
  display: grid;
  grid-template-columns: 44px minmax(0, 1fr) 200px;
  gap: 20px;
  align-items: start;
  padding: 24px 0 26px;
  border-bottom: 1px solid #eef2f8;
}

.wf-guide__step:last-child {
  border-bottom: 0;
}

.wf-guide__marker {
  position: relative;
  z-index: 1;
  display: inline-grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border: 1px solid #dfe5f0;
  border-radius: 50%;
  background: #ffffff;
  color: #8a98ab;
  font-size: 12px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  transition:
    background-color 0.3s ease,
    border-color 0.3s ease,
    color 0.3s ease,
    box-shadow 0.3s ease;
}

.wf-guide__step.is-done .wf-guide__marker {
  border-color: #c7d2fe;
  background: #eef2ff;
  color: #4f46e5;
}

.wf-guide__step.is-active .wf-guide__marker {
  border-color: transparent;
  background: linear-gradient(135deg, #4f46e5, #2f6fed 70%, #38bdf8);
  box-shadow: 0 10px 24px -12px rgba(79, 70, 229, 0.7);
  color: #ffffff;
}

.wf-guide__content {
  min-width: 0;
}

.wf-guide__kicker {
  margin: 0 0 6px;
  color: #94a3b8;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.16em;
  line-height: 1.4;
}

.wf-guide__step.is-active .wf-guide__kicker {
  color: var(--wf-indigo);
}

.wf-guide__step-title {
  margin: 0 0 8px;
  color: var(--wf-ink);
  font-size: 1.12rem;
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.45;
  transition: color 0.3s ease;
}

.wf-guide__step.is-active .wf-guide__step-title {
  color: #312e81;
}

.wf-guide__step-desc {
  max-width: 36em;
  margin: 0;
  color: var(--wf-muted);
  font-size: 0.9rem;
  line-height: 1.75;
}

.wf-guide__visual {
  display: flex;
  justify-content: flex-end;
  min-width: 0;
}

@media (max-width: 960px) {
  .wf-guide__layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .wf-guide__aside {
    display: none;
  }
}

@media (max-width: 700px) {
  .wf-guide__steps::before {
    top: 26px;
    bottom: 26px;
    left: 17px;
  }

  .wf-guide__step {
    grid-template-columns: 36px minmax(0, 1fr);
    gap: 10px 14px;
    padding: 20px 0 22px;
  }

  .wf-guide__marker {
    width: 34px;
    height: 34px;
    font-size: 11px;
  }

  .wf-guide__visual {
    grid-column: 2;
    justify-content: flex-start;
  }
}
</style>
