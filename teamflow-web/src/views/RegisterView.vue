<script setup lang="ts">
// 注册页：成功后自动登录并进入工作区列表。
import { reactive, ref } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const form = reactive({
  email: '',
  displayName: '',
  password: '',
  confirm: '',
})
const submitting = ref(false)

function validate(): string | null {
  if (!form.email.includes('@')) {
    return '请输入有效邮箱'
  }
  if (!form.displayName.trim()) {
    return '请输入昵称'
  }
  if (form.password.length < 8 || !/[A-Za-z]/.test(form.password) || !/[0-9]/.test(form.password)) {
    return '密码至少 8 位，且同时包含字母与数字'
  }
  if (form.password !== form.confirm) {
    return '两次输入的密码不一致'
  }
  return null
}

async function onSubmit(): Promise<void> {
  const problem = validate()
  if (problem) {
    ElMessage.warning(problem)
    return
  }
  submitting.value = true
  try {
    await auth.register({
      email: form.email.trim(),
      password: form.password,
      displayName: form.displayName.trim(),
    })
    ElMessage.success('注册成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/workspaces'
    await router.replace(redirect)
  } catch {
    ElMessage.error(auth.error ?? '注册失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <section class="card">
    <h1>创建账号</h1>
    <p class="hint">注册后即可创建工作区并邀请成员</p>
    <el-form label-position="top" @submit.prevent="onSubmit">
      <el-form-item label="邮箱">
        <el-input v-model="form.email" type="email" autocomplete="username" placeholder="user@example.com" />
      </el-form-item>
      <el-form-item label="昵称">
        <el-input v-model="form.displayName" maxlength="100" placeholder="显示名称" />
      </el-form-item>
      <el-form-item label="密码">
        <el-input v-model="form.password" type="password" autocomplete="new-password" show-password placeholder="至少 8 位，含字母和数字" />
      </el-form-item>
      <el-form-item label="确认密码">
        <el-input v-model="form.confirm" type="password" autocomplete="new-password" show-password placeholder="再次输入密码" />
      </el-form-item>
      <el-button type="primary" native-type="submit" :loading="submitting || auth.loading" style="width: 100%">
        注册
      </el-button>
      <p class="switch">
        已有账号？
        <el-button link type="primary" @click="router.push({ name: 'login' })">去登录</el-button>
      </p>
    </el-form>
    <p class="welcome-link">
      <RouterLink :to="{ name: 'welcome' }">先看看 TeamFlow 能做什么 →</RouterLink>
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
