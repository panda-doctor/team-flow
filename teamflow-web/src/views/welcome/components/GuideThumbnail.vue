<script setup lang="ts">
import type { GuideThumbnailKind } from '../content'

defineProps<{ kind: GuideThumbnailKind }>()
</script>

<template>
  <div class="wf-thumb" :class="`wf-thumb--${kind}`">
    <div v-if="kind === 'workspace'" class="thumb-window">
      <div class="thumb-head thumb-head--brand">
        <span class="thumb-mark"></span>
        <span>创建工作区</span>
      </div>
      <div class="thumb-input">星云产品组</div>
      <div class="thumb-input thumb-input--muted">团队协作与任务管理</div>
      <div class="thumb-foot">
        <span class="thumb-btn">创建工作区</span>
      </div>
    </div>

    <div v-else-if="kind === 'invite'" class="thumb-window">
      <div class="thumb-label">邀请成员</div>
      <div class="thumb-member">
        <span class="thumb-avatar tone-violet">林</span>
        <span class="thumb-name">林晓</span>
        <span class="thumb-tag">ADMIN</span>
      </div>
      <div class="thumb-member">
        <span class="thumb-avatar tone-cyan">苏</span>
        <span class="thumb-name">苏禾</span>
        <span class="thumb-tag">MEMBER</span>
      </div>
      <div class="thumb-input thumb-input--muted">member@example.com</div>
    </div>

    <div v-else-if="kind === 'project'" class="thumb-window">
      <div class="thumb-head">
        <span>官网体验改版</span>
        <span class="thumb-tag thumb-tag--green">ACTIVE</span>
      </div>
      <div class="thumb-meta">
        <span class="thumb-avatar tone-violet">林</span>
        负责人 · 林晓
      </div>
      <div class="thumb-progress"><i></i></div>
      <div class="thumb-foot">
        <span class="thumb-btn">新建项目</span>
      </div>
    </div>

    <div v-else-if="kind === 'task'" class="thumb-window">
      <div class="thumb-head">
        <span>新建任务</span>
        <span class="thumb-tag thumb-tag--orange">HIGH</span>
      </div>
      <div class="thumb-title">看板拖拽状态同步</div>
      <div class="thumb-meta">
        <span class="thumb-avatar tone-amber">陈</span>
        陈默 · 10-15
      </div>
      <div class="thumb-foot">
        <span class="thumb-btn">保存任务</span>
      </div>
    </div>

    <div v-else-if="kind === 'collaborate'" class="thumb-window">
      <div class="thumb-mini-board">
        <div class="thumb-col">
          <span class="thumb-col-title">待办</span>
          <span class="thumb-line"></span>
          <span class="thumb-line thumb-line--short"></span>
        </div>
        <div class="thumb-col">
          <span class="thumb-col-title">进行中</span>
          <span class="thumb-line is-blue"></span>
          <span class="thumb-line thumb-line--short is-blue"></span>
        </div>
      </div>
      <div class="thumb-comment">
        <span class="thumb-avatar tone-violet">林</span>
        <span>已同步，看板刷新了。</span>
        <i class="thumb-live"></i>
      </div>
    </div>

    <div v-else class="thumb-window">
      <div class="thumb-search">拖拽</div>
      <div class="thumb-result">
        <span class="thumb-line"></span>
        <span class="thumb-line thumb-line--short"></span>
      </div>
      <div class="thumb-doc">
        <span class="thumb-doc-title"></span>
        <span class="thumb-line"></span>
        <span class="thumb-line thumb-line--short"></span>
      </div>
    </div>
  </div>
</template>

<style scoped>
.wf-thumb {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  max-width: 200px;
  min-height: 124px;
  padding: 12px;
  border: 1px solid #e6ebf3;
  border-radius: 16px;
  background: linear-gradient(145deg, #f8faff 0%, #eef2ff 100%);
}

.thumb-window {
  display: flex;
  flex-direction: column;
  gap: 6px;
  width: 100%;
  padding: 9px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #ffffff;
  box-shadow: 0 10px 24px -18px rgba(15, 23, 42, 0.35);
  color: #475569;
  font-size: 9px;
  line-height: 1.4;
}

.thumb-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  color: #1e293b;
  font-size: 9.5px;
  font-weight: 600;
}

.thumb-mark {
  width: 15px;
  height: 15px;
  margin-right: 3px;
  border-radius: 5px;
  background: linear-gradient(140deg, #818cf8, #2f6fed 70%, #38bdf8);
}

.thumb-head--brand {
  justify-content: flex-start;
}

.thumb-input {
  padding: 4px 6px;
  border: 1px solid #e2e8f0;
  border-radius: 5px;
  color: #334155;
  font-size: 8.5px;
}

.thumb-input--muted {
  color: #94a3b8;
}

.thumb-foot {
  display: flex;
  justify-content: flex-end;
  margin-top: 1px;
}

.thumb-btn {
  padding: 3px 7px;
  border-radius: 5px;
  background: #2f6fed;
  color: #ffffff;
  font-size: 8px;
  font-weight: 600;
  line-height: 1.4;
}

.thumb-label {
  color: #1e293b;
  font-size: 9.5px;
  font-weight: 600;
}

.thumb-member {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 8px;
}

.thumb-name {
  color: #334155;
  font-weight: 500;
}

.thumb-tag {
  margin-left: auto;
  padding: 1px 4px;
  border-radius: 3px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 6.5px;
  font-weight: 700;
  letter-spacing: 0.03em;
  line-height: 1.5;
}

.thumb-tag--green {
  background: #ecfdf5;
  color: #047857;
}

.thumb-tag--orange {
  background: #fff7ed;
  color: #c2410c;
}

.thumb-avatar {
  display: inline-grid;
  place-items: center;
  flex: none;
  width: 16px;
  height: 16px;
  border-radius: 50%;
  color: #ffffff;
  font-size: 7px;
  font-weight: 600;
  line-height: 1;
}

.tone-violet {
  background: #7c3aed;
}

.tone-amber {
  background: #d97706;
}

.tone-cyan {
  background: #0891b2;
}

.thumb-meta {
  display: flex;
  align-items: center;
  gap: 5px;
  color: #94a3b8;
  font-size: 8px;
}

.thumb-progress {
  height: 4px;
  overflow: hidden;
  border-radius: 99px;
  background: #eef2f7;
}

.thumb-progress i {
  display: block;
  width: 62%;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #6366f1, #38bdf8);
}

.thumb-title {
  color: #1e293b;
  font-size: 9.5px;
  font-weight: 600;
}

.thumb-mini-board {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 5px;
}

.thumb-col {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 5px;
  border-radius: 6px;
  background: #f1f4f9;
}

.thumb-col-title {
  color: #64748b;
  font-size: 7px;
  font-weight: 600;
}

.thumb-line {
  display: block;
  width: 100%;
  height: 4px;
  border-radius: 99px;
  background: #dbe3ee;
}

.thumb-line--short {
  width: 62%;
}

.thumb-line.is-blue {
  background: #a5b4fc;
}

.thumb-comment {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 4px 5px;
  border-radius: 6px;
  background: #f8fafc;
  color: #64748b;
  font-size: 7px;
}

.thumb-live {
  flex: none;
  width: 5px;
  height: 5px;
  margin-left: auto;
  border-radius: 50%;
  background: #10b981;
  box-shadow: 0 0 0 2px rgba(16, 185, 129, 0.15);
}

.thumb-search {
  padding: 4px 6px;
  border: 1px solid #e2e8f0;
  border-radius: 5px;
  color: #334155;
  font-size: 8.5px;
}

.thumb-result {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 5px;
  border-radius: 6px;
  background: #eef2ff;
}

.thumb-doc {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 5px;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
}

.thumb-doc-title {
  display: block;
  width: 54%;
  height: 5px;
  border-radius: 99px;
  background: #94a3b8;
}
</style>
