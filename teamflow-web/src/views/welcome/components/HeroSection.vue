<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { scrollToSection } from '@/utils/scroll'
import BrandLogo from './BrandLogo.vue'
import WelcomeIcon from './WelcomeIcon.vue'

defineProps<{ revealed: boolean }>()

type HeroPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
type AvatarTone = 'violet' | 'amber' | 'blue' | 'cyan'

interface HeroTask {
  title: string
  priority: HeroPriority
  assignee: string
  tone: AvatarTone
  due: string
  floating?: boolean
}

interface HeroColumn {
  status: string
  label: string
  tone: 'slate' | 'blue' | 'rose' | 'emerald'
  tasks: HeroTask[]
}

const auth = useAuthStore()
const startTarget = computed(() => (auth.isAuthenticated
  ? { name: 'workspaces' }
  : { name: 'register' }))

const members: { initial: string; tone: AvatarTone }[] = [
  { initial: '林', tone: 'violet' },
  { initial: '陈', tone: 'amber' },
  { initial: '周', tone: 'blue' },
  { initial: '苏', tone: 'cyan' },
]

const columns: HeroColumn[] = [
  {
    status: 'TODO',
    label: '待办',
    tone: 'slate',
    tasks: [
      { title: '梳理官网首页信息架构', priority: 'HIGH', assignee: '林', tone: 'violet', due: '10-18', floating: true },
      { title: '整理发布检查清单', priority: 'MEDIUM', assignee: '苏', tone: 'cyan', due: '10-21' },
    ],
  },
  {
    status: 'IN_PROGRESS',
    label: '进行中',
    tone: 'blue',
    tasks: [
      { title: '设计系统图标库', priority: 'MEDIUM', assignee: '周', tone: 'blue', due: '10-16' },
      { title: '看板拖拽状态同步', priority: 'HIGH', assignee: '陈', tone: 'amber', due: '10-15' },
    ],
  },
  {
    status: 'BLOCKED',
    label: '阻塞',
    tone: 'rose',
    tasks: [
      { title: '迁移项目文档到知识库', priority: 'HIGH', assignee: '苏', tone: 'cyan', due: '10-22' },
    ],
  },
  {
    status: 'DONE',
    label: '完成',
    tone: 'emerald',
    tasks: [
      { title: '接入 WebSocket 通知', priority: 'URGENT', assignee: '陈', tone: 'amber', due: '10-12' },
      { title: '完成项目列表筛选', priority: 'LOW', assignee: '林', tone: 'violet', due: '10-11' },
    ],
  },
]
</script>

<template>
  <section
    id="top"
    class="wf-hero"
    :data-hero-ready="revealed ? 'true' : 'false'"
    aria-labelledby="wf-hero-title"
  >
    <div class="wf-hero__bg" aria-hidden="true">
      <div class="wf-hero__aura wf-hero__aura--one" data-parallax="88"><span></span></div>
      <div class="wf-hero__aura wf-hero__aura--two" data-parallax="64"><span></span></div>
      <div class="wf-hero__aura wf-hero__aura--three" data-parallax="104"><span></span></div>
      <div class="wf-hero__grid" data-parallax="26"></div>
      <div class="wf-hero__ring wf-hero__ring--one" data-parallax="46"></div>
      <div class="wf-hero__ring wf-hero__ring--two" data-parallax="68"></div>
      <span class="wf-hero__dot wf-hero__dot--one" data-parallax="34"></span>
      <span class="wf-hero__dot wf-hero__dot--two" data-parallax="52"></span>
    </div>

    <div class="wf-container wf-hero__inner">
      <div class="wf-hero__copy">
        <p class="wf-hero__eyebrow wf-hero-anim">
          <span class="wf-hero__eyebrow-dot"></span>
          TeamFlow · 让团队协作更加简单
        </p>
        <h1 id="wf-hero-title" class="wf-hero__title">
          <span class="wf-hero__line wf-hero-anim">让团队协作，</span>
          <span class="wf-hero__line wf-hero__line--accent wf-hero-anim">流畅而有序。</span>
        </h1>
        <p class="wf-hero__subtitle wf-hero-anim">
          从项目规划到任务执行，从实时沟通到团队知识沉淀，TeamFlow 帮助团队在一个平台中完成协作与管理。
        </p>
        <div class="wf-hero__actions wf-hero-anim">
          <RouterLink class="wf-btn wf-btn--primary wf-btn--large" :to="startTarget">
            开始使用
            <WelcomeIcon name="arrow-right" />
          </RouterLink>
          <button class="wf-btn wf-btn--ghost wf-btn--large" type="button" @click="scrollToSection('features')">
            探索功能
            <WelcomeIcon name="arrow-down" />
          </button>
        </div>
        <p class="wf-hero__keywords wf-hero-anim">Projects · Tasks · Collaboration · Knowledge</p>
      </div>

      <div class="wf-hero__visual wf-hero-anim" aria-hidden="true">
        <div class="wf-hero__preview" data-parallax="14">
          <div class="hero-app">
            <div class="hero-app__chrome">
              <span class="hero-app__dots"><i></i><i></i><i></i></span>
              <span class="hero-app__chrome-title">TeamFlow · 工作区预览</span>
            </div>
            <div class="hero-app__header">
              <span class="hero-brand"><BrandLogo :size="18" /></span>
              <span class="hero-chip">
                星云产品组
                <WelcomeIcon name="chevron-down" />
              </span>
              <span class="hero-header__spacer"></span>
              <span class="hero-live"><i></i>实时</span>
              <span class="hero-bell">
                <WelcomeIcon name="bell" />
                <i></i>
              </span>
              <span class="hero-avatar hero-avatar--violet">林</span>
            </div>
            <div class="hero-app__body">
              <div class="hero-project">
                <div>
                  <p class="hero-project__crumb">项目 / 官网体验改版</p>
                  <div class="hero-project__title">官网体验改版</div>
                </div>
                <div class="hero-project__right">
                  <span class="hero-avatars">
                    <span
                      v-for="member in members"
                      :key="member.initial"
                      class="hero-avatar"
                      :class="`hero-avatar--${member.tone}`"
                    >
                      {{ member.initial }}
                    </span>
                  </span>
                  <span class="hero-newtask">
                    <WelcomeIcon name="plus" />
                    新建任务
                  </span>
                </div>
              </div>
              <div class="hero-board">
                <div v-for="column in columns" :key="column.status" class="hero-col">
                  <div class="hero-col__head">
                    <span class="hero-col__name">
                      <i class="hero-dot" :class="`hero-dot--${column.tone}`"></i>
                      {{ column.label }}
                    </span>
                    <span class="hero-col__count">{{ column.tasks.length }}</span>
                  </div>
                  <div
                    v-for="task in column.tasks"
                    :key="task.title"
                    class="hero-card"
                    :class="{ 'hero-card--float': task.floating }"
                  >
                    <div class="hero-card__top">
                      <span class="hero-priority" :class="`hero-priority--${task.priority.toLowerCase()}`">
                        {{ task.priority }}
                      </span>
                      <span class="hero-card__title">{{ task.title }}</span>
                    </div>
                    <div class="hero-card__meta">
                      <span
                        class="hero-avatar hero-avatar--xs"
                        :class="`hero-avatar--${task.tone}`"
                      >
                        {{ task.assignee }}
                      </span>
                      <span>{{ task.due }}</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="wf-hero__float wf-hero__float--live" data-parallax="28">
          <i></i>
          实时已连接
        </div>
        <div class="wf-hero__float wf-hero__float--notice" data-parallax="44">
          <span class="hero-avatar hero-avatar--amber">陈</span>
          <div>
            <p><strong>陈默</strong> 评论了任务</p>
            <p class="wf-hero__notice-task">「看板拖拽状态同步」</p>
            <span class="wf-hero__notice-time">刚刚 · 实时同步</span>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.wf-hero {
  position: relative;
  display: flex;
  align-items: center;
  min-height: 100vh;
  min-height: 100svh;
  padding: clamp(132px, 16vh, 172px) 0 clamp(88px, 11vh, 116px);
  overflow: hidden;
  background: #060a18;
  color: #ffffff;
}

.wf-hero__bg {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}

.wf-hero__bg::before {
  content: "";
  position: absolute;
  inset: 0;
  background:
    radial-gradient(55% 55% at 12% 18%, rgba(99, 102, 241, 0.3), transparent 62%),
    radial-gradient(42% 50% at 88% 25%, rgba(34, 211, 238, 0.2), transparent 62%),
    radial-gradient(46% 46% at 50% 105%, rgba(79, 70, 229, 0.18), transparent 65%),
    linear-gradient(180deg, #050814 0%, #070c1e 52%, #0a1027 100%);
}

.wf-hero__aura {
  position: absolute;
  border-radius: 50%;
}

.wf-hero__aura span {
  display: block;
  width: 100%;
  height: 100%;
  border-radius: inherit;
  background: inherit;
  animation: wf-aura-drift 22s ease-in-out infinite alternate;
}

.wf-hero__aura--one {
  top: -28%;
  left: -16%;
  width: min(680px, 70vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 45% 45%, rgba(99, 102, 241, 0.48), rgba(99, 102, 241, 0.12) 45%, transparent 68%);
}

.wf-hero__aura--two {
  top: 4%;
  right: -12%;
  width: min(520px, 52vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 50% 50%, rgba(34, 211, 238, 0.26), rgba(34, 211, 238, 0.06) 46%, transparent 68%);
}

.wf-hero__aura--two span {
  animation-duration: 28s;
  animation-direction: alternate-reverse;
}

.wf-hero__aura--three {
  bottom: -34%;
  left: 28%;
  width: min(640px, 64vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 50% 50%, rgba(124, 58, 237, 0.24), transparent 65%);
}

.wf-hero__aura--three span {
  animation-duration: 34s;
}

.wf-hero__grid {
  position: absolute;
  inset: -14% -8%;
  background-image:
    linear-gradient(rgba(148, 163, 184, 0.08) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.08) 1px, transparent 1px);
  background-size: 64px 64px;
  opacity: 0.75;
  -webkit-mask-image: radial-gradient(ellipse 62% 58% at 50% 42%, #000000 8%, transparent 76%);
  mask-image: radial-gradient(ellipse 62% 58% at 50% 42%, #000000 8%, transparent 76%);
}

.wf-hero__ring {
  position: absolute;
  border: 1px solid rgba(148, 163, 184, 0.14);
  border-radius: 50%;
}

.wf-hero__ring--one {
  top: 8%;
  right: -8%;
  width: min(560px, 46vw);
  aspect-ratio: 1;
}

.wf-hero__ring--two {
  top: 19%;
  right: 1%;
  width: min(360px, 30vw);
  aspect-ratio: 1;
  border-color: rgba(129, 140, 248, 0.2);
}

.wf-hero__dot {
  position: absolute;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #818cf8;
  box-shadow: 0 0 18px rgba(129, 140, 248, 0.8);
  opacity: 0.85;
}

.wf-hero__dot--one {
  top: 25%;
  left: 46%;
}

.wf-hero__dot--two {
  right: 12%;
  bottom: 17%;
  width: 5px;
  height: 5px;
  background: #38bdf8;
  box-shadow: 0 0 16px rgba(56, 189, 248, 0.85);
}

.wf-hero__inner {
  position: relative;
  z-index: 2;
  display: grid;
  grid-template-columns: minmax(0, 1.02fr) minmax(0, 0.98fr);
  gap: clamp(36px, 5vw, 72px);
  align-items: center;
}

.wf-hero__copy {
  min-width: 0;
}

.wf-hero__eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 22px;
  padding: 8px 14px;
  border: 1px solid rgba(165, 180, 252, 0.18);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.045);
  color: rgba(203, 213, 255, 0.86);
  font-size: 12.5px;
  letter-spacing: 0.04em;
  line-height: 1.4;
  backdrop-filter: blur(8px);
}

.wf-hero__eyebrow-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #5eead4;
  box-shadow: 0 0 0 4px rgba(94, 234, 212, 0.14);
}

.wf-hero__title {
  margin: 0 0 24px;
  font-family: var(--wf-font-display);
  font-size: clamp(2.55rem, 5.3vw, 4.55rem);
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1.1;
}

.wf-hero__line {
  display: block;
}

.wf-hero__line--accent {
  color: transparent;
  background: linear-gradient(100deg, #c7d2fe 0%, #9db8ff 42%, #7dd3fc 100%);
  -webkit-background-clip: text;
  background-clip: text;
}

.wf-hero__subtitle {
  max-width: 33em;
  margin: 0;
  color: rgba(203, 213, 246, 0.72);
  font-size: clamp(0.95rem, 1.25vw, 1.06rem);
  line-height: 1.85;
}

.wf-hero__actions {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 32px;
}

.wf-hero__keywords {
  margin: 34px 0 0;
  color: rgba(165, 180, 252, 0.6);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.16em;
  line-height: 1.6;
  text-transform: uppercase;
}

.wf-hero-anim {
  opacity: 0;
}

.wf-hero[data-hero-ready="true"] .wf-hero-anim {
  animation: wf-hero-rise 0.85s cubic-bezier(0.22, 1, 0.36, 1) both;
}

.wf-hero[data-hero-ready="true"] .wf-hero__eyebrow {
  animation-delay: 60ms;
}

.wf-hero[data-hero-ready="true"] .wf-hero__line:nth-child(1) {
  animation-delay: 160ms;
}

.wf-hero[data-hero-ready="true"] .wf-hero__line:nth-child(2) {
  animation-delay: 260ms;
}

.wf-hero[data-hero-ready="true"] .wf-hero__subtitle {
  animation-delay: 380ms;
}

.wf-hero[data-hero-ready="true"] .wf-hero__actions {
  animation-delay: 480ms;
}

.wf-hero[data-hero-ready="true"] .wf-hero__keywords {
  animation-delay: 580ms;
}

.wf-hero[data-hero-ready="true"] .wf-hero__visual {
  animation: wf-hero-visual 0.95s cubic-bezier(0.22, 1, 0.36, 1) both;
  animation-delay: 320ms;
}

.wf-hero__visual {
  position: relative;
  min-width: 0;
  padding: 10px 0;
}

.wf-hero__preview {
  position: relative;
  z-index: 1;
}

.wf-hero__preview::before {
  content: "";
  position: absolute;
  inset: -16% -14%;
  z-index: -1;
  background:
    radial-gradient(ellipse at 60% 45%, rgba(99, 102, 241, 0.35), transparent 62%),
    radial-gradient(ellipse at 30% 82%, rgba(34, 211, 238, 0.18), transparent 60%);
  pointer-events: none;
}

.hero-app {
  position: relative;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.16);
  border-radius: 18px;
  background: #ffffff;
  color: var(--wf-ink);
  box-shadow:
    0 40px 90px -30px rgba(3, 7, 24, 0.88),
    0 0 0 1px rgba(8, 12, 28, 0.05);
}

.hero-app__chrome {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 34px;
  padding: 0 14px;
  border-bottom: 1px solid #e3e8f0;
  background: #eef1f7;
  color: #7c8aa0;
  font-size: 10px;
}

.hero-app__dots {
  display: inline-flex;
  gap: 5px;
}

.hero-app__dots i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #cbd5e1;
}

.hero-app__dots i:nth-child(1) {
  background: #f6b3ae;
}

.hero-app__dots i:nth-child(2) {
  background: #f3d5a4;
}

.hero-app__dots i:nth-child(3) {
  background: #b8e0c8;
}

.hero-app__chrome-title {
  margin-left: 4px;
  letter-spacing: 0.02em;
}

.hero-app__header {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 46px;
  padding: 0 14px;
  border-bottom: 1px solid #e8edf5;
  background: #ffffff;
}

.hero-brand {
  display: inline-flex;
  align-items: center;
  color: #2f6fed;
}

.hero-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border: 1px solid #e3e8ef;
  border-radius: 6px;
  background: #f8fafc;
  color: #475569;
  font-size: 10px;
  line-height: 1.5;
}

.hero-header__spacer {
  flex: 1;
}

.hero-live {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 7px;
  border-radius: 999px;
  background: #ecfdf5;
  color: #047857;
  font-size: 9px;
  font-weight: 600;
  line-height: 1.5;
}

.hero-live i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.15);
}

.hero-bell {
  position: relative;
  display: inline-grid;
  place-items: center;
  color: #64748b;
  font-size: 13px;
}

.hero-bell i {
  position: absolute;
  top: 0;
  right: 0;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #ef4444;
  box-shadow: 0 0 0 1.5px #ffffff;
}

.hero-avatar {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 22px;
  height: 22px;
  border: 1.5px solid #ffffff;
  border-radius: 50%;
  color: #ffffff;
  font-size: 9px;
  font-weight: 600;
  line-height: 1;
}

.hero-avatar--violet {
  background: #7c3aed;
}

.hero-avatar--amber {
  background: #d97706;
}

.hero-avatar--blue {
  background: #2563eb;
}

.hero-avatar--cyan {
  background: #0891b2;
}

.hero-avatar--xs {
  width: 15px;
  height: 15px;
  border: 0;
  font-size: 7px;
}

.hero-app__body {
  padding: 14px 16px 16px;
  background: #f8f9fc;
}

.hero-project {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.hero-project__crumb {
  margin: 0 0 3px;
  color: #94a3b8;
  font-size: 8.5px;
  letter-spacing: 0.02em;
  line-height: 1.4;
}

.hero-project__title {
  color: #0f172a;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.hero-project__right {
  display: flex;
  align-items: center;
  gap: 9px;
}

.hero-avatars {
  display: inline-flex;
}

.hero-avatars .hero-avatar {
  width: 20px;
  height: 20px;
  font-size: 8px;
}

.hero-avatars .hero-avatar + .hero-avatar {
  margin-left: -6px;
}

.hero-newtask {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 5px 8px;
  border-radius: 6px;
  background: #2f6fed;
  color: #ffffff;
  font-size: 9px;
  font-weight: 600;
  line-height: 1.3;
  white-space: nowrap;
}

.hero-board {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.hero-col {
  min-width: 0;
  padding: 8px;
  border: 1px solid #e6ebf3;
  border-radius: 10px;
  background: #f1f4f9;
}

.hero-col__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 7px;
  color: #334155;
  font-size: 10px;
  font-weight: 600;
  line-height: 1.4;
}

.hero-col__name {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.hero-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #94a3b8;
}

.hero-dot--slate {
  background: #94a3b8;
}

.hero-dot--blue {
  background: #3b82f6;
}

.hero-dot--rose {
  background: #f43f5e;
}

.hero-dot--emerald {
  background: #10b981;
}

.hero-col__count {
  color: #94a3b8;
  font-weight: 500;
}

.hero-card {
  padding: 7px 8px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #ffffff;
  box-shadow: 0 2px 5px rgba(15, 23, 42, 0.04);
}

.hero-card + .hero-card {
  margin-top: 6px;
}

.hero-card--float {
  animation: wf-card-float 6.5s ease-in-out infinite;
}

.hero-card__top {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.hero-priority {
  align-self: flex-start;
  padding: 1.5px 4px;
  border-radius: 4px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 7px;
  font-weight: 700;
  letter-spacing: 0.04em;
  line-height: 1.4;
}

.hero-priority--low {
  background: #f1f5f9;
  color: #64748b;
}

.hero-priority--medium {
  background: #eef2ff;
  color: #4f46e5;
}

.hero-priority--high {
  background: #fff7ed;
  color: #c2410c;
}

.hero-priority--urgent {
  background: #fef2f2;
  color: #dc2626;
}

.hero-card__title {
  display: -webkit-box;
  overflow: hidden;
  color: #1e293b;
  font-size: 10.5px;
  font-weight: 500;
  line-height: 1.4;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.hero-card__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 6px;
  color: #94a3b8;
  font-size: 8.5px;
  line-height: 1.4;
}

.wf-hero__float {
  position: absolute;
  z-index: 3;
}

.wf-hero__float--live {
  top: 16px;
  right: -14px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 8px 12px;
  border: 1px solid rgba(255, 255, 255, 0.5);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.93);
  box-shadow: 0 18px 40px -18px rgba(2, 6, 23, 0.55);
  color: #0f766e;
  font-size: 11px;
  font-weight: 600;
  line-height: 1.4;
  backdrop-filter: blur(14px);
}

.wf-hero__float--live i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 4px rgba(16, 185, 129, 0.15);
  animation: wf-live-pulse 2.4s ease-out infinite;
}

.wf-hero__float--notice {
  bottom: -28px;
  left: -26px;
  display: flex;
  align-items: flex-start;
  gap: 9px;
  width: min(230px, 76%);
  padding: 11px 12px;
  border: 1px solid rgba(226, 232, 240, 0.9);
  border-radius: 13px;
  background: rgba(255, 255, 255, 0.97);
  box-shadow: 0 24px 50px -24px rgba(2, 6, 23, 0.55);
  color: #0f172a;
  font-size: 11px;
  backdrop-filter: blur(14px);
}

.wf-hero__float--notice .hero-avatar {
  width: 22px;
  height: 22px;
}

.wf-hero__float--notice p {
  margin: 0;
  color: #475569;
  font-size: 11px;
  line-height: 1.45;
}

.wf-hero__float--notice strong {
  color: #0f172a;
  font-weight: 600;
}

.wf-hero__notice-task {
  color: #334155 !important;
  font-weight: 500;
}

.wf-hero__notice-time {
  display: block;
  margin-top: 3px;
  color: #94a3b8;
  font-size: 10px;
}

@keyframes wf-hero-rise {
  from {
    opacity: 0;
    transform: translate3d(0, 22px, 0);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0);
  }
}

@keyframes wf-hero-visual {
  from {
    opacity: 0;
    transform: translate3d(0, 30px, 0) scale(0.97);
  }
  to {
    opacity: 1;
    transform: translate3d(0, 0, 0) scale(1);
  }
}

@keyframes wf-aura-drift {
  from {
    transform: translate3d(0, 0, 0) scale(1);
  }
  to {
    transform: translate3d(3%, 4%, 0) scale(1.06);
  }
}

@keyframes wf-card-float {
  0%,
  100% {
    transform: translate3d(0, 0, 0);
  }
  50% {
    transform: translate3d(0, -3px, 0);
  }
}

@keyframes wf-live-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.45);
  }
  70% {
    box-shadow: 0 0 0 7px rgba(16, 185, 129, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(16, 185, 129, 0);
  }
}

@media (max-width: 1080px) {
  .wf-hero {
    padding-top: 132px;
  }

  .wf-hero__inner {
    grid-template-columns: minmax(0, 1fr);
    gap: 54px;
  }

  .wf-hero__copy {
    max-width: 720px;
  }

  .wf-hero__title {
    font-size: clamp(2.5rem, 6.4vw, 4.2rem);
  }

  .wf-hero__visual {
    width: 100%;
    max-width: 720px;
    margin: 0 auto;
  }
}

@media (max-width: 640px) {
  .wf-hero {
    padding-top: 108px;
    padding-bottom: 80px;
  }

  .wf-hero__eyebrow {
    margin-bottom: 18px;
    padding: 7px 12px;
    font-size: 11.5px;
  }

  .wf-hero__title {
    margin-bottom: 20px;
    font-size: clamp(2.25rem, 10.4vw, 2.8rem);
  }

  .wf-hero__actions {
    margin-top: 28px;
  }

  .wf-hero__keywords {
    margin-top: 28px;
    font-size: 10px;
    letter-spacing: 0.12em;
  }

  .wf-hero__inner {
    gap: 46px;
  }

  .hero-board {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .hero-col:nth-child(n + 3) {
    display: none;
  }

  .hero-project__right {
    gap: 6px;
  }

  .hero-avatars {
    display: none;
  }

  .hero-app__body {
    padding: 12px 12px 14px;
  }

  .wf-hero__float--live {
    top: -10px;
    right: 8px;
  }

  .wf-hero__float--notice {
    bottom: -22px;
    left: 4px;
    width: min(212px, 84%);
  }

  .wf-hero__ring--one {
    top: 4%;
    right: -26%;
    width: 360px;
  }

  .wf-hero__ring--two {
    display: none;
  }
}

@media (max-width: 380px) {
  .hero-chip {
    display: none;
  }

  .wf-hero__float--notice {
    width: 190px;
    padding: 9px 10px;
  }
}

@media (prefers-reduced-motion: reduce) {
  .wf-hero-anim {
    opacity: 1 !important;
    animation: none !important;
  }
}
</style>
