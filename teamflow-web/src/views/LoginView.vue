<script setup lang="ts">
// 登录页：成功后跳回 redirect 参数指向的地址，默认进入工作区列表。
import { reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const form = reactive({
  email: '',
  password: '',
})

const submitting = ref(false)

async function onSubmit(): Promise<void> {
  if (!form.email || !form.password) {
    ElMessage.warning('请输入邮箱与密码')
    return
  }
  submitting.value = true
  try {
    await auth.login({ email: form.email, password: form.password })
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/workspaces'
    await router.replace(redirect)
  } catch {
    ElMessage.error(auth.error ?? '登录失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <section class="card">
    <h1>TeamFlow</h1>
    <p class="hint">登录以进入你的工作区</p>
    <el-form label-position="top" @submit.prevent="onSubmit">
      <el-form-item label="邮箱">
        <el-input v-model="form.email" type="email" autocomplete="username" placeholder="user@example.com" />
      </el-form-item>
      <el-form-item label="密码">
        <el-input
          v-model="form.password"
          type="password"
          autocomplete="current-password"
          placeholder="请输入密码"
          show-password
        />
      </el-form-item>
      <el-button type="primary" native-type="submit" :loading="submitting || auth.loading" style="width: 100%">
        登录
      </el-button>
      <p class="switch">
        还没有账号？
        <el-button link type="primary" @click="router.push({ name: 'register' })">去注册</el-button>
      </p>
    </el-form>
    <p class="welcome-link">
      <RouterLink :to="{ name: 'welcome' }">了解 TeamFlow 的产品与功能 →</RouterLink>
    </p>
  </section>
</template>

<style scoped>
.hint {
  margin-top: -8px;
  color: var(--tf-muted);
}

.switch {
  margin-top: 12px;
  font-size: 13px;
  color: var(--tf-muted);
}

.welcome-link {
  margin: 18px 0 0;
  padding-top: 14px;
  border-top: 1px solid var(--tf-border);
  font-size: 13px;
}

.welcome-link a {
  color: var(--tf-primary);
  text-decoration: none;
}

.welcome-link a:hover,
.welcome-link a:focus-visible {
  text-decoration: underline;
}
</style>
