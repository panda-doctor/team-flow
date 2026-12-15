<script setup lang="ts">
import { renderMarkdown } from '@/utils/markdown'
import WelcomeIcon from '../WelcomeIcon.vue'

const source = `# 看板拖拽与状态流转

看板包含待办、进行中、阻塞、完成、取消五列，拖拽卡片即可更新任务状态。

## 状态更新后

- 服务端校验任务状态机与版本号
- 通过 WebSocket 通知在线成员刷新看板
- 记录任务状态变更历史

> 归档项目只读，不能创建或移动任务。`

const previewHtml = renderMarkdown(source)

const searchResults: { before: string; after: string; snippet: string }[] = [
  { before: '看板', after: '与状态流转', snippet: '看板包含五列状态，拖拽卡片即可更新任务状态。' },
  { before: '', after: '排序交互说明', snippet: '跨列拖拽时校验状态机与版本号。' },
  { before: '', after: '后的实时同步', snippet: '通过 WebSocket 将变更推送给在线成员。' },
]
</script>

<template>
  <div class="wf-window knowledge-preview">
    <div class="wf-window__bar">
      <span class="wf-window__dots"><i></i><i></i><i></i></span>
      <span class="wf-window__title">文档中心 · 星云产品组</span>
      <span class="knowledge-preview__badge">Markdown</span>
    </div>

    <div class="knowledge-preview__body">
      <aside class="knowledge-preview__side">
        <div class="knowledge-preview__search">
          <WelcomeIcon name="search" />
          <span>拖拽</span>
          <span class="knowledge-preview__search-count">3</span>
        </div>
        <p class="knowledge-preview__side-label">搜索结果</p>
        <div
          v-for="(result, index) in searchResults"
          :key="result.after"
          class="knowledge-result"
          :class="{ 'is-active': index === 0 }"
        >
          <span class="knowledge-result__title">
            {{ result.before }}<mark>拖拽</mark>{{ result.after }}
          </span>
          <span class="knowledge-result__snippet">{{ result.snippet }}</span>
        </div>
        <p class="knowledge-preview__side-hint">按标题与正文搜索工作区文档</p>
      </aside>

      <section class="knowledge-preview__doc">
        <div class="knowledge-preview__doc-head">
          <div class="knowledge-preview__doc-title-wrap">
            <span class="knowledge-preview__doc-title">看板<mark>拖拽</mark>与状态流转</span>
            <span class="knowledge-preview__doc-meta">Markdown · v3</span>
          </div>
          <span class="knowledge-preview__new">＋ 新建文档</span>
        </div>
        <div class="knowledge-preview__panes">
          <div class="knowledge-preview__editor">
            <span class="knowledge-preview__pane-label">编辑</span>
            <pre>{{ source }}</pre>
          </div>
          <div class="knowledge-preview__rendered">
            <span class="knowledge-preview__pane-label">预览</span>
            <!-- eslint-disable-next-line vue/no-v-html -- 示例内容统一通过 renderMarkdown 消毒 -->
            <div class="knowledge-preview__markdown" v-html="previewHtml"></div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.knowledge-preview__badge {
  margin-left: auto;
  padding: 2px 6px;
  border-radius: 4px;
  background: #eef2ff;
  color: #4f46e5;
  font-size: 8px;
  font-weight: 700;
  letter-spacing: 0.03em;
  line-height: 1.5;
}

.knowledge-preview__body {
  display: grid;
  grid-template-columns: 172px minmax(0, 1fr);
  min-height: 330px;
  background: #f8f9fc;
}

.knowledge-preview__side {
  min-width: 0;
  padding: 13px 12px;
  border-right: 1px solid #e6ebf3;
  background: #fbfcff;
}

.knowledge-preview__search {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 8px;
  border: 1px solid #e2e8f0;
  border-radius: 7px;
  background: #ffffff;
  color: #475569;
  font-size: 9.5px;
  line-height: 1.4;
}

.knowledge-preview__search .wf-icon {
  color: #94a3b8;
  font-size: 11px;
}

.knowledge-preview__search-count {
  margin-left: auto;
  color: #94a3b8;
  font-size: 8px;
}

.knowledge-preview__side-label {
  margin: 11px 0 5px;
  color: #94a3b8;
  font-size: 8.5px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.knowledge-result {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 7px 8px;
  margin: 0 -4px;
  border-radius: 7px;
}

.knowledge-result.is-active {
  background: #eef2ff;
}

.knowledge-result__title {
  color: #334155;
  font-size: 9.5px;
  font-weight: 600;
  line-height: 1.45;
}

.knowledge-result__snippet {
  display: -webkit-box;
  overflow: hidden;
  color: #94a3b8;
  font-size: 8px;
  line-height: 1.5;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.knowledge-result mark,
.knowledge-preview__doc-title mark {
  padding: 0 1px;
  border-radius: 2px;
  background: #fde68a;
  color: inherit;
}

.knowledge-preview__side-hint {
  margin: 12px 0 0;
  color: #94a3b8;
  font-size: 8px;
  line-height: 1.5;
}

.knowledge-preview__doc {
  min-width: 0;
  padding: 13px 14px 14px;
  background: #ffffff;
}

.knowledge-preview__doc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 11px;
}

.knowledge-preview__doc-title-wrap {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: 7px;
  min-width: 0;
}

.knowledge-preview__doc-title {
  color: #0f172a;
  font-size: 13px;
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.3;
}

.knowledge-preview__doc-meta {
  color: #94a3b8;
  font-size: 8px;
}

.knowledge-preview__new {
  flex: none;
  padding: 4px 8px;
  border-radius: 6px;
  background: #2f6fed;
  color: #ffffff;
  font-size: 8.5px;
  font-weight: 600;
  line-height: 1.4;
  white-space: nowrap;
}

.knowledge-preview__panes {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 10px;
}

.knowledge-preview__editor,
.knowledge-preview__rendered {
  min-width: 0;
}

.knowledge-preview__pane-label {
  display: block;
  margin-bottom: 6px;
  color: #94a3b8;
  font-size: 8px;
  font-weight: 600;
  letter-spacing: 0.04em;
}

.knowledge-preview__editor pre {
  height: 238px;
  margin: 0;
  padding: 10px;
  overflow: auto;
  border: 1px solid #e2e8f0;
  border-radius: 8px;
  background: #f8fafc;
  color: #475569;
  font-family: "Cascadia Code", Consolas, "Courier New", monospace;
  font-size: 8px;
  line-height: 1.65;
  white-space: pre-wrap;
  word-break: break-word;
}

.knowledge-preview__markdown {
  height: 238px;
  padding: 10px 11px;
  overflow: auto;
  border: 1px solid #e6ebf3;
  border-radius: 8px;
  background: #ffffff;
}

.knowledge-preview__markdown :deep(h1) {
  margin: 0 0 7px;
  color: #0f172a;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: -0.02em;
  line-height: 1.35;
}

.knowledge-preview__markdown :deep(p) {
  margin: 0 0 8px;
  color: #475569;
  font-size: 9px;
  line-height: 1.7;
}

.knowledge-preview__markdown :deep(h2) {
  margin: 10px 0 5px;
  color: #1e293b;
  font-size: 10.5px;
  font-weight: 700;
  line-height: 1.4;
}

.knowledge-preview__markdown :deep(ul) {
  padding-left: 15px;
  margin: 0 0 8px;
}

.knowledge-preview__markdown :deep(li) {
  margin: 3px 0;
  color: #475569;
  font-size: 8.5px;
  line-height: 1.6;
}

.knowledge-preview__markdown :deep(blockquote) {
  margin: 8px 0 0;
  padding: 6px 8px;
  border-left: 2px solid #c7d2fe;
  border-radius: 4px;
  background: #f5f7ff;
  color: #64748b;
  font-size: 8px;
  line-height: 1.6;
}

.knowledge-preview__markdown :deep(blockquote p) {
  margin: 0;
  color: inherit;
  font-size: inherit;
}

@media (max-width: 620px) {
  .knowledge-preview__body {
    grid-template-columns: minmax(0, 1fr);
  }

  .knowledge-preview__side {
    padding: 10px 12px;
    border-right: 0;
    border-bottom: 1px solid #e6ebf3;
  }

  .knowledge-preview__side-label,
  .knowledge-preview__side-hint,
  .knowledge-result__snippet {
    display: none;
  }

  .knowledge-result {
    margin: 0;
    padding: 6px 4px;
  }

  .knowledge-preview__panes {
    grid-template-columns: minmax(0, 1fr);
  }

  .knowledge-preview__editor pre {
    height: 116px;
  }

  .knowledge-preview__markdown {
    height: 190px;
  }
}
</style>
