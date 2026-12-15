<script setup lang="ts">
import WelcomeIcon from '../WelcomeIcon.vue'

const comments: { author: string; initial: string; role: string; tone: string; content: string; time: string }[] = [
  {
    author: '陈默',
    initial: '陈',
    role: 'ADMIN',
    tone: 'amber',
    content: '拖拽后状态已经同步，另一端的看板也刷新了。',
    time: '刚刚',
  },
  {
    author: '林晓',
    initial: '林',
    role: 'OWNER',
    tone: 'violet',
    content: '我把通知也补到任务卡片了，麻烦再看下。',
    time: '刚刚',
  },
]

const notifications: { text: string; time: string }[] = [
  { text: '陈默 更新了任务状态：进行中', time: '刚刚' },
  { text: '林晓 在任务「看板拖拽状态同步」中发表了评论', time: '刚刚' },
  { text: '新任务「迁移项目文档到知识库」', time: '1 分钟前' },
]
</script>

<template>
  <div class="wf-window realtime-preview">
    <div class="wf-window__bar">
      <span class="wf-window__dots"><i></i><i></i><i></i></span>
      <span class="wf-window__title">实时协作 · 官网体验改版</span>
      <span class="realtime-preview__conn">
        <i></i>
        WebSocket 已连接
      </span>
    </div>

    <div class="realtime-preview__body">
      <section class="realtime-preview__main">
        <div class="realtime-preview__taskhead">
          <div>
            <p class="realtime-preview__crumb">任务评论</p>
            <div class="realtime-preview__name">看板拖拽状态同步</div>
            <span class="realtime-preview__linked">关联文档 · 任务流转规则</span>
          </div>
          <span class="realtime-preview__status">IN_PROGRESS</span>
        </div>

        <div class="realtime-preview__thread">
          <div v-for="comment in comments" :key="comment.author" class="realtime-comment">
            <span class="realtime-preview__avatar" :class="`tone-${comment.tone}`">
              {{ comment.initial }}
            </span>
            <div class="realtime-comment__body">
              <div class="realtime-comment__head">
                <strong>{{ comment.author }}</strong>
                <span class="realtime-comment__role">{{ comment.role }}</span>
                <span class="realtime-comment__time">{{ comment.time }}</span>
              </div>
              <p>{{ comment.content }}</p>
            </div>
          </div>
        </div>

        <div class="realtime-preview__input">
          <span>写下评论…</span>
          <span class="realtime-preview__send">发送</span>
        </div>
      </section>

      <aside class="realtime-preview__side">
        <div class="realtime-preview__side-head">
          <span>实时通知</span>
          <span class="realtime-preview__bell">
            <WelcomeIcon name="bell" />
            <i></i>
          </span>
        </div>
        <div
          v-for="(notice, index) in notifications"
          :key="notice.text"
          class="realtime-notice"
          :class="{ 'is-latest': index === 0 }"
        >
          <span class="realtime-notice__dot"></span>
          <div>
            <p>{{ notice.text }}</p>
            <span>{{ notice.time }}</span>
          </div>
        </div>
        <p class="realtime-preview__side-foot">任务变更与评论会通过 WebSocket 推送到在线成员。</p>
      </aside>
    </div>
  </div>
</template>

<style scoped>
.realtime-preview__conn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-left: auto;
  color: #047857;
  font-size: 9px;
  font-weight: 600;
  line-height: 1.4;
  white-space: nowrap;
}

.realtime-preview__conn i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.15);
  animation: wf-realtime-pulse 2.4s ease-out infinite;
}

.realtime-preview__body {
  display: grid;
  grid-template-columns: minmax(0, 1.3fr) minmax(0, 0.82fr);
  min-height: 300px;
  background: #f8f9fc;
}

.realtime-preview__main {
  min-width: 0;
  padding: 14px 16px 15px;
  background: #ffffff;
}

.realtime-preview__taskhead {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.realtime-preview__crumb {
  margin: 0 0 3px;
  color: #94a3b8;
  font-size: 8.5px;
  line-height: 1.4;
}

.realtime-preview__name {
  color: #0f172a;
  font-size: 14px;
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.25;
}

.realtime-preview__linked {
  display: inline-block;
  margin-top: 5px;
  padding: 2px 6px;
  border-radius: 4px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 8px;
  line-height: 1.5;
}

.realtime-preview__status {
  flex: none;
  padding: 3px 6px;
  border-radius: 4px;
  background: #eff6ff;
  color: #2563eb;
  font-size: 7px;
  font-weight: 700;
  letter-spacing: 0.04em;
  line-height: 1.5;
}

.realtime-preview__thread {
  display: flex;
  flex-direction: column;
  gap: 11px;
  padding: 10px 0;
  border-top: 1px solid #eef2f7;
  border-bottom: 1px solid #eef2f7;
}

.realtime-comment {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.realtime-preview__avatar {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  color: #ffffff;
  font-size: 8px;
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

.realtime-comment__body {
  min-width: 0;
}

.realtime-comment__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  color: #334155;
  font-size: 9px;
  line-height: 1.4;
}

.realtime-comment__head strong {
  font-weight: 600;
}

.realtime-comment__role {
  padding: 1px 4px;
  border-radius: 3px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 6.5px;
  font-weight: 700;
  letter-spacing: 0.03em;
}

.realtime-comment__time {
  color: #94a3b8;
  font-size: 8px;
}

.realtime-comment p {
  margin: 4px 0 0;
  color: #475569;
  font-size: 9.5px;
  line-height: 1.65;
}

.realtime-preview__input {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
  padding: 7px 8px 7px 10px;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #fbfcff;
  color: #94a3b8;
  font-size: 9px;
}

.realtime-preview__send {
  padding: 4px 8px;
  border-radius: 5px;
  background: #e2e8f0;
  color: #94a3b8;
  font-size: 8px;
  font-weight: 600;
}

.realtime-preview__side {
  min-width: 0;
  padding: 14px 14px 15px;
  border-left: 1px solid #e6ebf3;
}

.realtime-preview__side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 11px;
  color: #0f172a;
  font-size: 11px;
  font-weight: 700;
}

.realtime-preview__bell {
  position: relative;
  display: inline-grid;
  place-items: center;
  color: #64748b;
  font-size: 12px;
}

.realtime-preview__bell i {
  position: absolute;
  top: 0;
  right: 0;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #ef4444;
  box-shadow: 0 0 0 1.5px #f8f9fc;
  animation: wf-realtime-pulse 2.4s ease-out infinite;
}

.realtime-notice {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  padding: 8px 0;
  border-bottom: 1px solid #edf1f6;
}

.realtime-notice__dot {
  flex: none;
  width: 5px;
  height: 5px;
  margin-top: 4px;
  border-radius: 50%;
  background: #cbd5e1;
}

.realtime-notice.is-latest .realtime-notice__dot {
  background: #4f46e5;
  box-shadow: 0 0 0 3px rgba(79, 70, 229, 0.12);
}

.realtime-notice p {
  margin: 0;
  color: #475569;
  font-size: 8.5px;
  line-height: 1.55;
}

.realtime-notice span {
  display: block;
  margin-top: 2px;
  color: #94a3b8;
  font-size: 7.5px;
}

.realtime-preview__side-foot {
  margin: 12px 0 0;
  color: #94a3b8;
  font-size: 8px;
  line-height: 1.65;
}

@keyframes wf-realtime-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.45);
  }
  70% {
    box-shadow: 0 0 0 6px rgba(16, 185, 129, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(16, 185, 129, 0);
  }
}

@media (max-width: 620px) {
  .realtime-preview__body {
    grid-template-columns: minmax(0, 1fr);
  }

  .realtime-preview__side {
    border-top: 1px solid #e6ebf3;
    border-left: 0;
  }

  .realtime-preview__side-foot {
    display: none;
  }
}
</style>
