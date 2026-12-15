<script setup lang="ts">
import type { WelcomeIconName } from '../icons'
import WelcomeIcon from './WelcomeIcon.vue'

interface Capability {
  icon: WelcomeIconName
  title: string
  label: string
  description: string
}

interface RoleInfo {
  role: string
  level: number
  description: string
}

const capabilities: Capability[] = [
  {
    icon: 'layers',
    title: '多租户数据隔离',
    label: 'Workspace isolation',
    description: '工作区是数据边界，业务查询按工作区隔离；非成员访问统一按不可见处理。',
  },
  {
    icon: 'users',
    title: '基于角色的访问控制',
    label: 'RBAC',
    description: 'OWNER / ADMIN / MANAGER / MEMBER / VIEWER 五级角色，敏感操作要求最低角色并由服务端校验。',
  },
  {
    icon: 'key',
    title: 'JWT 身份认证',
    label: 'JWT + Refresh Cookie',
    description: 'Access Token 使用 HS256 签名，Refresh Token 仅通过 HttpOnly Cookie 下发并在刷新时轮换。',
  },
  {
    icon: 'shield',
    title: '资源级权限校验',
    label: 'Resource-level checks',
    description: '项目、任务、评论与文档逐个校验成员身份和角色；归档项目自动只读。',
  },
]

const roles: RoleInfo[] = [
  { role: 'OWNER', level: 5, description: '工作区所有者，可转让或删除工作区，拥有全部管理权限。' },
  { role: 'ADMIN', level: 4, description: '管理成员、角色与邀请，可管理项目并查看审计日志。' },
  { role: 'MANAGER', level: 3, description: '创建并管理项目、删除任务，参与日常协作。' },
  { role: 'MEMBER', level: 2, description: '创建与编辑任务、发表评论、编辑文档。' },
  { role: 'VIEWER', level: 1, description: '只读成员，可查看工作区内容，不能修改任务与文档。' },
]
</script>

<template>
  <section id="security" class="wf-section wf-anchor wf-security" aria-labelledby="wf-security-title">
    <div class="wf-security__glow" aria-hidden="true"></div>
    <div class="wf-container">
      <div class="wf-section-head wf-security__head" data-reveal>
        <p class="wf-eyebrow">Security &amp; Access</p>
        <h2 id="wf-security-title" class="wf-h2">让协作高效，也让管理更加安全。</h2>
        <p class="wf-lead">
          权限不只依赖前端隐藏按钮。每次请求都由服务端校验成员身份、资源归属与角色等级。
        </p>
      </div>

      <div class="wf-security__grid">
        <div class="wf-security__capabilities" data-reveal>
          <article v-for="capability in capabilities" :key="capability.title" class="wf-capability">
            <span class="wf-capability__icon">
              <WelcomeIcon :name="capability.icon" />
            </span>
            <div class="wf-capability__head">
              <h3>{{ capability.title }}</h3>
              <span class="wf-capability__label">{{ capability.label }}</span>
            </div>
            <p>{{ capability.description }}</p>
          </article>
        </div>

        <div class="wf-roles" data-reveal>
          <div class="wf-roles__head">
            <div>
              <p class="wf-roles__eyebrow">Role-based access</p>
              <h3>五级角色，按需授权</h3>
            </div>
            <span class="wf-roles__badge">RBAC</span>
          </div>
          <ol class="wf-roles__list">
            <li v-for="role in roles" :key="role.role" class="wf-role">
              <div class="wf-role__top">
                <span class="wf-role__name">{{ role.role }}</span>
                <span class="wf-role__bars" aria-hidden="true">
                  <i
                    v-for="bar in 5"
                    :key="bar"
                    :class="{ 'is-on': bar <= role.level }"
                  ></i>
                </span>
              </div>
              <p>{{ role.description }}</p>
            </li>
          </ol>
          <p class="wf-roles__note">
            OWNER 只能通过所有权转让产生；ADMIN 不能修改 OWNER 或其他 ADMIN。
          </p>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.wf-security {
  overflow: hidden;
  background: #ffffff;
}

.wf-security__glow {
  position: absolute;
  top: 4%;
  right: -12%;
  width: min(620px, 52vw);
  aspect-ratio: 1;
  border-radius: 50%;
  background: radial-gradient(circle at 50% 50%, rgba(99, 102, 241, 0.12), transparent 65%);
  pointer-events: none;
}

.wf-security .wf-container {
  position: relative;
  z-index: 1;
}

.wf-security__head {
  max-width: 800px;
}

.wf-security__grid {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(0, 0.95fr);
  gap: 24px;
  align-items: start;
}

.wf-security__capabilities {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.wf-capability {
  display: flex;
  flex-direction: column;
  padding: 22px;
  border: 1px solid var(--wf-line);
  border-radius: 18px;
  background: #fbfcff;
  transition:
    transform 0.35s cubic-bezier(0.22, 1, 0.36, 1),
    border-color 0.35s ease,
    box-shadow 0.35s ease,
    background-color 0.35s ease;
}

.wf-capability:hover {
  border-color: rgba(79, 70, 229, 0.28);
  background: #ffffff;
  box-shadow: 0 24px 50px -36px rgba(79, 70, 229, 0.45);
  transform: translateY(-4px);
}

.wf-capability__icon {
  display: inline-grid;
  place-items: center;
  width: 42px;
  height: 42px;
  margin-bottom: 18px;
  border-radius: 12px;
  background: #eef2ff;
  color: var(--wf-indigo);
  font-size: 20px;
}

.wf-capability__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.wf-capability__head h3 {
  margin: 0;
  color: var(--wf-ink);
  font-size: 1rem;
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.4;
}

.wf-capability__label {
  padding: 2px 6px;
  border: 1px solid #e2e8f0;
  border-radius: 4px;
  color: #8a98ab;
  font-size: 8.5px;
  font-weight: 600;
  letter-spacing: 0.05em;
  line-height: 1.4;
  text-transform: uppercase;
}

.wf-capability p {
  margin: 0;
  color: var(--wf-muted);
  font-size: 0.86rem;
  line-height: 1.75;
}

.wf-roles {
  position: relative;
  padding: 28px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.08);
  border-radius: 24px;
  background:
    radial-gradient(circle at 100% 0%, rgba(99, 102, 241, 0.35), transparent 46%),
    linear-gradient(160deg, #0b1228 0%, #080d1e 100%);
  box-shadow: 0 34px 80px -50px rgba(2, 6, 23, 0.6);
  color: #e2e8f0;
}

.wf-roles__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  padding-bottom: 18px;
}

.wf-roles__eyebrow {
  margin: 0 0 6px;
  color: #a5b4fc;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.16em;
  text-transform: uppercase;
}

.wf-roles__head h3 {
  margin: 0;
  color: #ffffff;
  font-size: 1.25rem;
  font-weight: 700;
  letter-spacing: -0.01em;
  line-height: 1.4;
}

.wf-roles__badge {
  flex: none;
  padding: 5px 9px;
  border: 1px solid rgba(165, 180, 252, 0.25);
  border-radius: 6px;
  background: rgba(99, 102, 241, 0.14);
  color: #c7d2fe;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.wf-roles__list {
  padding: 0;
  margin: 0;
  list-style: none;
}

.wf-role {
  padding: 14px 0;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
}

.wf-role__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.wf-role__name {
  color: #ffffff;
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.wf-role__bars {
  display: inline-flex;
  gap: 3px;
}

.wf-role__bars i {
  width: 14px;
  height: 5px;
  border-radius: 99px;
  background: rgba(255, 255, 255, 0.12);
}

.wf-role__bars i.is-on {
  background: linear-gradient(90deg, #818cf8, #38bdf8);
}

.wf-role p {
  margin: 6px 0 0;
  color: rgba(203, 213, 225, 0.65);
  font-size: 0.82rem;
  line-height: 1.65;
}

.wf-roles__note {
  margin: 16px 0 0;
  padding-top: 14px;
  border-top: 1px solid rgba(255, 255, 255, 0.07);
  color: rgba(165, 180, 252, 0.65);
  font-size: 11px;
  line-height: 1.65;
}

@media (max-width: 1024px) {
  .wf-security__grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 640px) {
  .wf-security__capabilities {
    grid-template-columns: minmax(0, 1fr);
    gap: 14px;
  }

  .wf-capability {
    padding: 20px;
  }

  .wf-roles {
    padding: 22px;
    border-radius: 20px;
  }
}
</style>
