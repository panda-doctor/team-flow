<script setup lang="ts">
type PreviewPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT'
type PreviewTone = 'violet' | 'amber' | 'blue' | 'cyan'

interface PreviewCard {
  title: string
  priority: PreviewPriority
  initial: string
  tone: PreviewTone
  due: string
  floating?: boolean
}

interface PreviewColumn {
  status: string
  label: string
  tone: 'slate' | 'blue' | 'rose' | 'emerald'
  cards: PreviewCard[]
}

const members: { initial: string; tone: PreviewTone }[] = [
  { initial: '林', tone: 'violet' },
  { initial: '陈', tone: 'amber' },
  { initial: '周', tone: 'blue' },
  { initial: '苏', tone: 'cyan' },
]

const columns: PreviewColumn[] = [
  {
    status: 'TODO',
    label: '待办',
    tone: 'slate',
    cards: [
      { title: '梳理官网首页信息架构', priority: 'HIGH', initial: '林', tone: 'violet', due: '10-18' },
      { title: '整理发布检查清单', priority: 'MEDIUM', initial: '苏', tone: 'cyan', due: '10-21' },
    ],
  },
  {
    status: 'IN_PROGRESS',
    label: '进行中',
    tone: 'blue',
    cards: [
      { title: '设计系统图标库', priority: 'MEDIUM', initial: '周', tone: 'blue', due: '10-16', floating: true },
      { title: '看板拖拽状态同步', priority: 'HIGH', initial: '陈', tone: 'amber', due: '10-15' },
    ],
  },
  {
    status: 'BLOCKED',
    label: '阻塞',
    tone: 'rose',
    cards: [
      { title: '迁移项目文档到知识库', priority: 'HIGH', initial: '苏', tone: 'cyan', due: '10-22' },
    ],
  },
  {
    status: 'DONE',
    label: '完成',
    tone: 'emerald',
    cards: [
      { title: '接入 WebSocket 通知', priority: 'URGENT', initial: '陈', tone: 'amber', due: '10-12' },
      { title: '完成项目列表筛选', priority: 'LOW', initial: '林', tone: 'violet', due: '10-11' },
    ],
  },
]
</script>

<template>
  <div class="wf-window kanban-preview">
    <div class="wf-window__bar">
      <span class="wf-window__dots"><i></i><i></i><i></i></span>
      <span class="wf-window__title">看板 · 官网体验改版</span>
    </div>

    <div class="kanban-preview__body">
      <div class="kanban-preview__toolbar">
        <div>
          <p class="kanban-preview__crumb">项目看板 / 星云产品组</p>
          <div class="kanban-preview__name">官网体验改版</div>
        </div>
        <div class="kanban-preview__tools">
          <span class="kanban-preview__avatars">
            <span
              v-for="member in members"
              :key="member.initial"
              class="kanban-preview__avatar"
              :class="`tone-${member.tone}`"
            >
              {{ member.initial }}
            </span>
          </span>
          <span class="kanban-preview__create">＋ 新建任务</span>
        </div>
      </div>

      <div class="kanban-preview__board">
        <div v-for="column in columns" :key="column.status" class="kanban-preview__col">
          <div class="kanban-preview__col-head">
            <span class="kanban-preview__col-name">
              <i class="kanban-dot" :class="`kanban-dot--${column.tone}`"></i>
              {{ column.label }}
            </span>
            <span class="kanban-preview__count">{{ column.cards.length }}</span>
          </div>
          <div
            v-for="card in column.cards"
            :key="card.title"
            class="kanban-preview__card"
            :class="{ 'is-floating': card.floating }"
          >
            <span class="kanban-priority" :class="`kanban-priority--${card.priority.toLowerCase()}`">
              {{ card.priority }}
            </span>
            <span class="kanban-preview__card-title">{{ card.title }}</span>
            <div class="kanban-preview__card-meta">
              <span class="kanban-preview__who">
                <i class="kanban-preview__xs-avatar" :class="`tone-${card.tone}`">{{ card.initial }}</i>
                {{ card.due }}
              </span>
            </div>
          </div>
          <span v-if="column.cards.length === 0" class="kanban-preview__empty">拖拽任务到这里</span>
        </div>
      </div>

      <div class="kanban-preview__hint">
        <span>支持 TODO · IN_PROGRESS · BLOCKED · DONE · CANCELLED</span>
        <span class="kanban-preview__hint-key">拖拽卡片调整状态与顺序</span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.kanban-preview__body {
  padding: 14px 16px 14px;
  background: #f8f9fc;
}

.kanban-preview__toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 11px;
}

.kanban-preview__crumb {
  margin: 0 0 3px;
  color: #94a3b8;
  font-size: 8.5px;
  line-height: 1.4;
}

.kanban-preview__name {
  color: #0f172a;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.2;
}

.kanban-preview__tools {
  display: flex;
  align-items: center;
  gap: 9px;
}

.kanban-preview__avatars {
  display: inline-flex;
}

.kanban-preview__avatar {
  display: inline-grid;
  place-items: center;
  width: 20px;
  height: 20px;
  border: 1.5px solid #ffffff;
  border-radius: 50%;
  color: #ffffff;
  font-size: 7.5px;
  font-weight: 600;
  line-height: 1;
}

.kanban-preview__avatar + .kanban-preview__avatar {
  margin-left: -6px;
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

.kanban-preview__create {
  padding: 5px 8px;
  border-radius: 6px;
  background: #2f6fed;
  color: #ffffff;
  font-size: 9px;
  font-weight: 600;
  line-height: 1.3;
  white-space: nowrap;
}

.kanban-preview__board {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.kanban-preview__col {
  min-width: 0;
  min-height: 150px;
  padding: 8px;
  border: 1px solid #e6ebf3;
  border-radius: 10px;
  background: #f1f4f9;
}

.kanban-preview__col-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 7px;
  color: #334155;
  font-size: 10px;
  font-weight: 600;
  line-height: 1.4;
}

.kanban-preview__col-name {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.kanban-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #94a3b8;
}

.kanban-dot--slate {
  background: #94a3b8;
}

.kanban-dot--blue {
  background: #3b82f6;
}

.kanban-dot--rose {
  background: #f43f5e;
}

.kanban-dot--emerald {
  background: #10b981;
}

.kanban-preview__count {
  color: #94a3b8;
  font-weight: 500;
}

.kanban-preview__card {
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding: 8px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #ffffff;
  box-shadow: 0 2px 5px rgba(15, 23, 42, 0.04);
}

.kanban-preview__card + .kanban-preview__card {
  margin-top: 6px;
}

.kanban-preview__card.is-floating {
  animation: wf-kanban-card-float 7s ease-in-out infinite;
}

.kanban-priority {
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

.kanban-priority--low {
  background: #f1f5f9;
  color: #64748b;
}

.kanban-priority--medium {
  background: #eef2ff;
  color: #4f46e5;
}

.kanban-priority--high {
  background: #fff7ed;
  color: #c2410c;
}

.kanban-priority--urgent {
  background: #fef2f2;
  color: #dc2626;
}

.kanban-preview__card-title {
  display: -webkit-box;
  overflow: hidden;
  color: #1e293b;
  font-size: 10.5px;
  font-weight: 500;
  line-height: 1.4;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.kanban-preview__card-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 1px;
  color: #94a3b8;
  font-size: 8.5px;
}

.kanban-preview__who {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.kanban-preview__xs-avatar {
  display: inline-grid;
  place-items: center;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  color: #ffffff;
  font-size: 7px;
  font-style: normal;
  font-weight: 600;
  line-height: 1;
}

.kanban-preview__empty {
  display: block;
  padding: 16px 6px;
  border: 1px dashed #dbe3ee;
  border-radius: 8px;
  color: #94a3b8;
  font-size: 9px;
  text-align: center;
}

.kanban-preview__hint {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 10px;
  color: #94a3b8;
  font-size: 8px;
  line-height: 1.5;
}

.kanban-preview__hint-key {
  flex: none;
  color: #64748b;
}

@keyframes wf-kanban-card-float {
  0%,
  100% {
    transform: translate3d(0, 0, 0);
  }
  50% {
    transform: translate3d(0, -3px, 0);
  }
}

@media (max-width: 620px) {
  .kanban-preview__board {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .kanban-preview__col {
    min-height: 0;
  }

  .kanban-preview__avatars {
    display: none;
  }

  .kanban-preview__hint {
    align-items: flex-start;
    flex-direction: column;
    gap: 2px;
  }
}
</style>
