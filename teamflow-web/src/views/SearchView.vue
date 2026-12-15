<script setup lang="ts">
// 文档检索：工作区隔离的 ILIKE + trigram 相似度排序，单页 20 条。
import { computed, ref } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { searchDocuments, type DocumentSummary } from '@/api/documents'
import { apiErrorMessage } from '@/api/errors'

const route = useRoute()
const workspaceId = computed(() => Number(route.params.workspaceId))

const keyword = ref('')
const results = ref<DocumentSummary[]>([])
const total = ref(0)
const page = ref(0)
const size = 20
const loading = ref(false)
const searched = ref(false)

async function search(resetPage = true): Promise<void> {
  const q = keyword.value.trim()
  if (!q) {
    ElMessage.warning('请输入搜索关键词')
    return
  }
  if (resetPage) {
    page.value = 0
  }
  loading.value = true
  try {
    const data = await searchDocuments(workspaceId.value, q, page.value, size)
    results.value = data.items
    total.value = data.total
    searched.value = true
  } catch (error) {
    ElMessage.error(apiErrorMessage(error, '搜索失败，请稍后重试'))
  } finally {
    loading.value = false
  }
}

</script>

<template>
  <section class="page">
    <div class="page-head">
      <div>
        <el-button link @click="$router.push({ name: 'workspace-detail', params: { workspaceId } })">← 返回工作区</el-button>
        <h1>文档检索</h1>
        <p class="muted">按标题与正文匹配；中文按部分匹配召回，不是完整分词。</p>
      </div>
      <el-button @click="$router.push({ name: 'documents', params: { workspaceId } })">文档中心</el-button>
    </div>

    <div class="search-bar">
      <el-input
        v-model="keyword"
        maxlength="100"
        placeholder="输入关键词，例如：发布、Release、上线步骤"
        @keyup.enter="search()"
      />
      <el-button type="primary" :loading="loading" @click="search()">搜索</el-button>
    </div>

    <div v-loading="loading" class="results">
      <el-empty v-if="searched && results.length === 0" description="没有匹配的文档" />
      <el-empty v-else-if="!searched" description="输入关键词开始搜索" />
      <div v-for="document in results" :key="document.id" class="result">
        <RouterLink
          class="result-title"
          :to="{ name: 'documents', params: { workspaceId }, query: { documentId: document.id } }"
        >
          {{ document.title }}
        </RouterLink>
        <div class="result-snippet">{{ document.summary || '（空文档）' }}</div>
        <div class="result-meta">更新于 {{ new Date(document.updatedAt).toLocaleString() }}</div>
      </div>
      <el-pagination
        v-if="total > size"
        class="pager"
        layout="prev, pager, next"
        :total="total"
        :page-size="size"
        :current-page="page + 1"
        @current-change="(value: number) => { page = value - 1; search(false) }"
      />
    </div>
  </section>
</template>

<style scoped>
.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.muted {
  color: var(--tf-muted);
  margin: 4px 0 0;
}

.search-bar {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.results {
  min-height: 200px;
}

.result {
  border-bottom: 1px solid var(--tf-border);
  padding: 12px 0;
}

.result-title {
  display: inline-block;
  font-weight: 600;
  color: var(--tf-primary);
  text-decoration: none;
}

.result-title:hover,
.result-title:focus-visible {
  text-decoration: underline;
}

.result-snippet {
  color: var(--tf-text);
  margin: 6px 0;
}

.result-meta {
  color: var(--tf-muted);
  font-size: 12px;
}

.pager {
  margin-top: 16px;
  justify-content: flex-end;
}
</style>
