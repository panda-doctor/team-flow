<script setup lang="ts">
import { RouterLink, RouterView } from 'vue-router'
</script>

<template>
  <div class="app-shell">
    <header class="app-header">
      <RouterLink class="brand" to="/">TeamFlow</RouterLink>
      <span class="tagline">多租户团队协作与任务管理</span>
    </header>
    <main class="app-main">
      <RouterView />
    </main>
  </div>
</template>
