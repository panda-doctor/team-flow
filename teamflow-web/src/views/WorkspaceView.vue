<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()

async function onLogout(): Promise<void> {
  await auth.logout()
  await router.replace({ name: 'login' })
}
</script>

<template>
  <section class="page">
    <h1>工作区</h1>
    <p>当前用户：{{ auth.currentUser?.displayName ?? '未登录' }}</p>
    <el-empty description="工作区列表将在 W1 认证与租户模块中实现" />
    <el-button @click="onLogout">退出登录</el-button>
  </section>
</template>
