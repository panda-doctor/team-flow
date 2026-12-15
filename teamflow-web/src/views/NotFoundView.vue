<script setup lang="ts">
// 404 页面：未知路由或已删除/不可见资源的统一出口。
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const message = computed(() => typeof route.query.message === 'string'
  ? route.query.message
  : '页面不存在，或你访问的资源已被删除。')
</script>

<template>
  <section class="page status-page">
    <el-result icon="warning" title="404" :sub-title="message">
      <template #extra>
        <el-button type="primary" @click="router.push({ name: 'workspaces' })">
          返回工作区列表
        </el-button>
        <el-button @click="router.back()">返回上一页</el-button>
      </template>
    </el-result>
  </section>
</template>
