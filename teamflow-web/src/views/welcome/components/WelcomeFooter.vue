<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { scrollToSection, scrollToTop } from '@/utils/scroll'
import BrandLogo from './BrandLogo.vue'
import WelcomeIcon from './WelcomeIcon.vue'

const auth = useAuthStore()
const year = new Date().getFullYear()
const startTarget = computed(() => (auth.isAuthenticated
  ? { name: 'workspaces' }
  : { name: 'register' }))
</script>

<template>
  <div class="wf-footer-root">
    <section id="start" class="wf-cta wf-anchor" aria-labelledby="wf-cta-title">
      <div class="wf-cta__bg" aria-hidden="true">
        <span class="wf-cta__orb wf-cta__orb--one" data-parallax="64"></span>
        <span class="wf-cta__orb wf-cta__orb--two" data-parallax="42"></span>
        <span class="wf-cta__grid" data-parallax="20"></span>
      </div>
      <div class="wf-container wf-cta__inner" data-reveal>
        <p class="wf-eyebrow wf-eyebrow--light">Ready to Start</p>
        <h2 id="wf-cta-title" class="wf-cta__title">准备好让团队协作更进一步了吗？</h2>
        <p class="wf-cta__desc">从一个工作区开始，让项目、任务和知识有序连接。</p>
        <div class="wf-cta__actions">
          <RouterLink class="wf-btn wf-btn--primary wf-btn--large" :to="startTarget">
            立即开始使用
            <WelcomeIcon name="arrow-right" />
          </RouterLink>
          <button class="wf-btn wf-btn--ghost wf-btn--large" type="button" @click="scrollToTop">
            返回顶部
            <WelcomeIcon name="arrow-up" />
          </button>
        </div>
      </div>
    </section>

    <footer class="wf-footer">
      <div class="wf-container wf-footer__inner">
        <div class="wf-footer__brand">
          <a class="wf-footer__logo" href="#top" aria-label="返回 TeamFlow 首页" @click.prevent="scrollToTop">
            <BrandLogo :size="30" />
          </a>
          <p class="wf-footer__desc">
            TeamFlow 帮助团队在一个平台中完成项目、任务、沟通与知识管理。
          </p>
          <p class="wf-footer__keywords">Projects · Tasks · Collaboration · Knowledge</p>
        </div>

        <nav class="wf-footer__links" aria-label="页脚导航">
          <div class="wf-footer__col">
            <p class="wf-footer__col-title">产品介绍</p>
            <a class="wf-footer__link" href="#product" @click.prevent="scrollToSection('product')">产品价值</a>
            <a class="wf-footer__link" href="#features" @click.prevent="scrollToSection('features')">核心功能</a>
            <a class="wf-footer__link" href="#security" @click.prevent="scrollToSection('security')">权限与安全</a>
          </div>
          <div class="wf-footer__col">
            <p class="wf-footer__col-title">使用指南</p>
            <a class="wf-footer__link" href="#guide" @click.prevent="scrollToSection('guide')">六步上手</a>
            <a class="wf-footer__link" href="#top" @click.prevent="scrollToTop">回到顶部</a>
          </div>
          <div class="wf-footer__col">
            <p class="wf-footer__col-title">开始使用</p>
            <template v-if="auth.isAuthenticated">
              <RouterLink class="wf-footer__link" :to="{ name: 'workspaces' }">进入工作区</RouterLink>
            </template>
            <template v-else>
              <RouterLink class="wf-footer__link" :to="{ name: 'login' }">登录</RouterLink>
              <RouterLink class="wf-footer__link" :to="{ name: 'register' }">免费注册</RouterLink>
            </template>
          </div>
        </nav>
      </div>

      <div class="wf-footer__bottom">
        <div class="wf-container wf-footer__bottom-inner">
          <span>© {{ year }} TeamFlow. All rights reserved.</span>
          <span>让团队协作，流畅而有序。</span>
        </div>
      </div>
    </footer>
  </div>
</template>

<style scoped>
.wf-footer-root {
  background: #070c1c;
  color: #ffffff;
}

.wf-cta {
  position: relative;
  padding: clamp(78px, 9vw, 122px) 0;
  overflow: hidden;
  background: #070c1c;
}

.wf-cta__bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.wf-cta__orb {
  position: absolute;
  border-radius: 50%;
}

.wf-cta__orb--one {
  top: -50%;
  left: 6%;
  width: min(640px, 58vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 50% 50%, rgba(99, 102, 241, 0.32), transparent 66%);
}

.wf-cta__orb--two {
  right: -12%;
  bottom: -60%;
  width: min(720px, 62vw);
  aspect-ratio: 1;
  background: radial-gradient(circle at 50% 50%, rgba(56, 189, 248, 0.18), transparent 66%);
}

.wf-cta__grid {
  position: absolute;
  inset: -20% -10%;
  background-image:
    linear-gradient(rgba(148, 163, 184, 0.07) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.07) 1px, transparent 1px);
  background-size: 64px 64px;
  opacity: 0.7;
  -webkit-mask-image: radial-gradient(ellipse 62% 66% at 50% 50%, #000000 6%, transparent 76%);
  mask-image: radial-gradient(ellipse 62% 66% at 50% 50%, #000000 6%, transparent 76%);
}

.wf-cta__inner {
  position: relative;
  z-index: 1;
  max-width: 800px;
  text-align: center;
}

.wf-cta__title {
  margin: 14px 0 16px;
  color: #ffffff;
  font-family: var(--wf-font-display);
  font-size: clamp(1.95rem, 3.7vw, 3.15rem);
  font-weight: 800;
  letter-spacing: -0.035em;
  line-height: 1.18;
  text-wrap: balance;
}

.wf-cta__desc {
  margin: 0 auto;
  color: rgba(203, 213, 246, 0.72);
  font-size: clamp(0.95rem, 1.15vw, 1.05rem);
  line-height: 1.8;
}

.wf-cta__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 14px;
  margin-top: 32px;
}

.wf-footer {
  padding: 54px 0 0;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  background: #070c1c;
}

.wf-footer__inner {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(0, 1fr);
  gap: 44px;
  padding-bottom: 44px;
}

.wf-footer__logo {
  display: inline-flex;
  border-radius: 12px;
  color: #ffffff;
  text-decoration: none;
}

.wf-footer__desc {
  max-width: 350px;
  margin: 16px 0 10px;
  color: rgba(203, 213, 225, 0.62);
  font-size: 0.88rem;
  line-height: 1.8;
}

.wf-footer__keywords {
  margin: 0;
  color: rgba(165, 180, 252, 0.5);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.16em;
  line-height: 1.6;
  text-transform: uppercase;
}

.wf-footer__links {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 24px;
}

.wf-footer__col-title {
  margin: 0 0 12px;
  color: rgba(165, 180, 252, 0.62);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.wf-footer__link {
  display: block;
  margin-top: 10px;
  color: rgba(226, 232, 255, 0.72);
  font-size: 0.86rem;
  line-height: 1.5;
  text-decoration: none;
  transition: color 0.25s ease;
}

.wf-footer__link:hover {
  color: #ffffff;
}

.wf-footer__bottom {
  border-top: 1px solid rgba(255, 255, 255, 0.08);
}

.wf-footer__bottom-inner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding-top: 18px;
  padding-bottom: 18px;
  color: rgba(148, 163, 184, 0.55);
  font-size: 11.5px;
  line-height: 1.6;
}

@media (max-width: 768px) {
  .wf-footer__inner {
    grid-template-columns: minmax(0, 1fr);
    gap: 32px;
  }

  .wf-cta__actions {
    margin-top: 28px;
  }

  .wf-footer__bottom-inner {
    flex-direction: column;
    align-items: flex-start;
    gap: 6px;
  }
}

@media (max-width: 420px) {
  .wf-footer__links {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 22px 18px;
  }
}
</style>
