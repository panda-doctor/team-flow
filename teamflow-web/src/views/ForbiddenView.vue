<script setup lang="ts">
// 403 页面：资源可见但当前角色无权执行或查看。
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()
const message = computed(() => typeof route.query.message === 'string'
  ? route.query.message
  : '当前账号没有权限访问该页面。')
</script>

<template>
  <section class="page status-page">
    <el-result icon="error" title="403" :sub-title="message">
      <template #extra>
        <el-button type="primary" @click="router.push({ name: 'workspaces' })">
          返回工作区列表
        </el-button>
        <el-button @click="router.back()">返回上一页</el-button>
      </template>
    </el-result>
  </section>
</template>
