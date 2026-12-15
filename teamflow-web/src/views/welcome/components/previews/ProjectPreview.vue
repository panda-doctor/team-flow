<script setup lang="ts">
interface ProjectStats {
  todo: number
  inProgress: number
  blocked: number
  done: number
}

interface ProjectRow {
  name: string
  description: string
  owner: string
  ownerInitial: string
  tone: string
  status: 'ACTIVE' | 'ARCHIVED'
  stats: ProjectStats
}

const projects: ProjectRow[] = [
  {
    name: '官网体验改版',
    description: '品牌官网信息架构与视觉升级',
    owner: '林晓',
    ownerInitial: '林',
    tone: 'violet',
    status: 'ACTIVE',
    stats: { todo: 2, inProgress: 2, blocked: 1, done: 3 },
  },
  {
    name: '移动端工作台',
    description: '移动端看板与任务详情',
    owner: '陈默',
    ownerInitial: '陈',
    tone: 'amber',
    status: 'ACTIVE',
    stats: { todo: 1, inProgress: 2, blocked: 0, done: 2 },
  },
  {
    name: '历史数据迁移',
    description: '旧项目资料归档与迁移',
    owner: '周舟',
    ownerInitial: '周',
    tone: 'blue',
    status: 'ARCHIVED',
    stats: { todo: 0, inProgress: 0, blocked: 0, done: 4 },
  },
]

const members: { name: string; initial: string; role: string; tone: string }[] = [
  { name: '林晓', initial: '林', role: 'OWNER', tone: 'violet' },
  { name: '陈默', initial: '陈', role: 'ADMIN', tone: 'amber' },
  { name: '周舟', initial: '周', role: 'MANAGER', tone: 'blue' },
  { name: '苏禾', initial: '苏', role: 'MEMBER', tone: 'cyan' },
]

function totalTasks(stats: ProjectStats): number {
  return stats.todo + stats.inProgress + stats.blocked + stats.done
}
</script>

<template>
  <div class="wf-window project-preview">
    <div class="wf-window__bar">
      <span class="wf-window__dots"><i></i><i></i><i></i></span>
      <span class="wf-window__title">项目 · 星云产品组</span>
    </div>

    <div class="project-preview__body">
      <div class="project-preview__toolbar">
        <div class="project-preview__heading">
          <span class="project-preview__title">项目</span>
          <span class="project-preview__subtitle">统一管理团队项目与进度</span>
        </div>
        <div class="project-preview__tools">
          <span class="project-preview__chip is-active">全部</span>
          <span class="project-preview__chip">ACTIVE</span>
          <span class="project-preview__chip">ARCHIVED</span>
          <span class="project-preview__create">＋ 新建项目</span>
        </div>
      </div>

      <div class="project-preview__table">
        <div class="project-preview__row project-preview__row--head">
          <span>项目</span>
          <span>状态</span>
          <span>负责人</span>
          <span>任务进度</span>
        </div>
        <div v-for="project in projects" :key="project.name" class="project-preview__row">
          <div class="project-preview__main">
            <span class="project-preview__name">{{ project.name }}</span>
            <span class="project-preview__desc">{{ project.description }}</span>
          </div>
          <span class="project-preview__status" :class="`is-${project.status.toLowerCase()}`">
            {{ project.status }}
          </span>
          <span class="project-preview__owner">
            <span class="project-preview__avatar" :class="`tone-${project.tone}`">
              {{ project.ownerInitial }}
            </span>
            {{ project.owner }}
          </span>
          <div class="project-preview__progress">
            <div class="project-preview__bar">
              <i
                v-if="project.stats.done > 0"
                class="is-done"
                :style="{ flexGrow: project.stats.done }"
              ></i>
              <i
                v-if="project.stats.blocked > 0"
                class="is-blocked"
                :style="{ flexGrow: project.stats.blocked }"
              ></i>
              <i
                v-if="project.stats.inProgress > 0"
                class="is-progress"
                :style="{ flexGrow: project.stats.inProgress }"
              ></i>
              <i
                v-if="project.stats.todo > 0"
                class="is-todo"
                :style="{ flexGrow: project.stats.todo }"
              ></i>
            </div>
            <span class="project-preview__count">
              完成 {{ project.stats.done }}/{{ totalTasks(project.stats) }}
            </span>
          </div>
        </div>
      </div>

      <div class="project-preview__team">
        <span class="project-preview__team-label">工作区成员</span>
        <div class="project-preview__members">
          <span v-for="member in members" :key="member.name" class="project-preview__member">
            <span class="project-preview__avatar" :class="`tone-${member.tone}`">{{ member.initial }}</span>
            <span class="project-preview__member-name">{{ member.name }}</span>
            <span class="project-preview__role">{{ member.role }}</span>
          </span>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.project-preview__body {
  padding: 14px 16px 16px;
  background: #f8f9fc;
}

.project-preview__toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 11px;
}

.project-preview__heading {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
}

.project-preview__title {
  color: #0f172a;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.project-preview__subtitle {
  overflow: hidden;
  color: #94a3b8;
  font-size: 9px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-preview__tools {
  display: flex;
  align-items: center;
  gap: 5px;
  flex: none;
}

.project-preview__chip {
  padding: 3px 7px;
  border: 1px solid #e3e8f0;
  border-radius: 5px;
  background: #ffffff;
  color: #64748b;
  font-size: 8px;
  font-weight: 600;
  line-height: 1.5;
  white-space: nowrap;
}

.project-preview__chip.is-active {
  border-color: #c7d2fe;
  background: #eef2ff;
  color: #4338ca;
}

.project-preview__create {
  padding: 4px 8px;
  border-radius: 6px;
  background: #2f6fed;
  color: #ffffff;
  font-size: 8.5px;
  font-weight: 600;
  line-height: 1.4;
  white-space: nowrap;
}

.project-preview__table {
  overflow: hidden;
  border: 1px solid #e6ebf3;
  border-radius: 10px;
  background: #ffffff;
}

.project-preview__row {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) 62px 70px minmax(0, 1fr);
  align-items: center;
  gap: 10px;
  padding: 9px 11px;
  border-top: 1px solid #eef2f7;
  color: #475569;
  font-size: 10px;
  line-height: 1.4;
}

.project-preview__row--head {
  border-top: 0;
  background: #f5f7fb;
  color: #8a98ab;
  font-size: 9px;
  font-weight: 600;
}

.project-preview__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.project-preview__name {
  overflow: hidden;
  color: #1e293b;
  font-size: 10.5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-preview__desc {
  overflow: hidden;
  color: #94a3b8;
  font-size: 9px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-preview__status {
  justify-self: start;
  padding: 2px 5px;
  border-radius: 4px;
  font-size: 7.5px;
  font-weight: 700;
  letter-spacing: 0.03em;
  line-height: 1.5;
}

.project-preview__status.is-active {
  background: #ecfdf5;
  color: #047857;
}

.project-preview__status.is-archived {
  background: #f1f5f9;
  color: #64748b;
}

.project-preview__owner {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
  overflow: hidden;
  font-size: 9px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.project-preview__avatar {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 17px;
  height: 17px;
  border-radius: 50%;
  color: #ffffff;
  font-size: 7.5px;
  font-weight: 600;
  line-height: 1;
}

.tone-violet {
  background: #7c3aed;
}

.tone-amber {
  background: #d97706;
}

.tone-blue {
  background: #2563eb;
}

.tone-cyan {
  background: #0891b2;
}

.project-preview__progress {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.project-preview__bar {
  display: flex;
  gap: 2px;
  width: 100%;
  height: 5px;
  overflow: hidden;
  border-radius: 99px;
  background: #eef2f7;
}

.project-preview__bar i {
  height: 100%;
  min-width: 0;
  flex-basis: 0;
  border-radius: 99px;
}

.project-preview__bar .is-done {
  background: #10b981;
}

.project-preview__bar .is-progress {
  background: #3b82f6;
}

.project-preview__bar .is-blocked {
  background: #f43f5e;
}

.project-preview__bar .is-todo {
  background: #cbd5e1;
}

.project-preview__count {
  color: #8a98ab;
  font-size: 8px;
  line-height: 1.3;
  white-space: nowrap;
}

.project-preview__team {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding: 10px 11px;
  border: 1px solid #e6ebf3;
  border-radius: 10px;
  background: #ffffff;
}

.project-preview__team-label {
  flex: none;
  color: #8a98ab;
  font-size: 8.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.project-preview__members {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  min-width: 0;
}

.project-preview__member {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  min-width: 0;
  font-size: 8.5px;
  color: #475569;
  white-space: nowrap;
}

.project-preview__member-name {
  font-weight: 500;
}

.project-preview__role {
  padding: 1px 4px;
  border-radius: 3px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 6.5px;
  font-weight: 700;
  letter-spacing: 0.03em;
}

@media (max-width: 620px) {
  .project-preview__subtitle,
  .project-preview__tools .project-preview__chip:nth-child(2),
  .project-preview__tools .project-preview__chip:nth-child(3) {
    display: none;
  }

  .project-preview__row {
    grid-template-columns: minmax(0, 1fr) 58px 64px;
    gap: 8px;
  }

  .project-preview__row > :nth-child(4) {
    display: none;
  }

  .project-preview__role {
    display: none;
  }

  .project-preview__team {
    align-items: flex-start;
    flex-direction: column;
    gap: 7px;
  }
}
</style>
