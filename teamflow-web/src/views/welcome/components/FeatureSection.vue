<script setup lang="ts">
import type { WelcomeIconName } from '../icons'
import WelcomeIcon from './WelcomeIcon.vue'

type ValueTone = 'indigo' | 'blue' | 'cyan' | 'violet'

interface ValueItem {
  icon: WelcomeIconName
  title: string
  description: string
  tone: ValueTone
}

const values: ValueItem[] = [
  {
    icon: 'projects',
    title: '项目管理',
    description: '统一管理团队项目和工作进度，项目状态与成员分工清晰可控。',
    tone: 'indigo',
  },
  {
    icon: 'tasks',
    title: '任务协作',
    description: '通过 Kanban 看板追踪任务状态，负责人、优先级与截止时间一目了然。',
    tone: 'blue',
  },
  {
    icon: 'realtime',
    title: '实时协作',
    description: '成员之间实时同步任务变更和评论，协作进展无需手动刷新。',
    tone: 'cyan',
  },
  {
    icon: 'knowledge',
    title: '知识管理',
    description: '沉淀团队文档和项目知识，用文档搜索快速找到需要的资料。',
    tone: 'violet',
  },
]
</script>

<template>
  <section id="product" class="wf-section wf-anchor wf-values" aria-labelledby="wf-values-title">
    <div class="wf-container">
      <div class="wf-section-head wf-section-head--center" data-reveal>
        <p class="wf-eyebrow">Why TeamFlow</p>
        <h2 id="wf-values-title" class="wf-h2">一个平台，连接整个团队的工作流程。</h2>
        <p class="wf-lead">
          项目、任务、沟通与知识不再分散在多个工具里。TeamFlow 把它们放在同一个工作区中，让协作有清晰的位置。
        </p>
      </div>

      <div class="wf-values__grid" data-reveal>
        <article
          v-for="value in values"
          :key="value.title"
          class="wf-value"
          :class="`wf-value--${value.tone}`"
        >
          <span class="wf-value__icon">
            <WelcomeIcon :name="value.icon" />
          </span>
          <h3 class="wf-value__title">{{ value.title }}</h3>
          <p class="wf-value__description">{{ value.description }}</p>
        </article>
      </div>
    </div>
  </section>
</template>

<style scoped>
.wf-values {
  background: #ffffff;
}

.wf-values__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 18px;
}

.wf-value {
  position: relative;
  padding: 28px 24px 26px;
  border: 1px solid var(--wf-line);
  border-radius: 20px;
  background: #fbfcff;
  transition:
    transform 0.35s cubic-bezier(0.22, 1, 0.36, 1),
    border-color 0.35s ease,
    box-shadow 0.35s ease,
    background-color 0.35s ease;
}

.wf-value:hover {
  border-color: rgba(79, 70, 229, 0.32);
  background: #ffffff;
  box-shadow: 0 26px 54px -34px rgba(79, 70, 229, 0.45);
  transform: translateY(-5px);
}

.wf-value__icon {
  display: inline-grid;
  place-items: center;
  width: 48px;
  height: 48px;
  margin-bottom: 20px;
  border-radius: 14px;
  color: #4f46e5;
  font-size: 22px;
  transition: transform 0.35s cubic-bezier(0.22, 1, 0.36, 1);
}

.wf-value:hover .wf-value__icon {
  transform: translateY(-2px) rotate(-3deg) scale(1.04);
}

.wf-value--indigo .wf-value__icon {
  background: #eef2ff;
  color: #4f46e5;
}

.wf-value--blue .wf-value__icon {
  background: #eff6ff;
  color: #2563eb;
}

.wf-value--cyan .wf-value__icon {
  background: #ecfeff;
  color: #0891b2;
}

.wf-value--violet .wf-value__icon {
  background: #f5f3ff;
  color: #7c3aed;
}

.wf-value__title {
  margin: 0 0 10px;
  color: var(--wf-ink);
  font-size: 1.08rem;
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.4;
}

.wf-value__description {
  margin: 0;
  color: var(--wf-muted);
  font-size: 0.9rem;
  line-height: 1.8;
}

@media (max-width: 1024px) {
  .wf-values__grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .wf-values__grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 14px;
  }

  .wf-value {
    padding: 24px 22px;
  }
}
</style>
