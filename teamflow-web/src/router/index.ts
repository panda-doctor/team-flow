/** 路由表与登录守卫；首次导航会先尝试用 Refresh Cookie 恢复会话。 */
import { createRouter, createWebHistory } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      // 根路径是产品入口：守卫恢复会话后按登录态分流到欢迎页或工作区
      path: '/',
      name: 'home',
      component: () => import('@/views/welcome/WelcomePage.vue'),
      meta: { public: true, standalone: true },
    },
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/LoginView.vue'),
      meta: { public: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/RegisterView.vue'),
      meta: { public: true },
    },
    {
      path: '/welcome',
      name: 'welcome',
      component: () => import('@/views/welcome/WelcomePage.vue'),
      meta: { public: true, standalone: true },
    },
    {
      path: '/workspaces',
      name: 'workspaces',
      component: () => import('@/views/WorkspaceListView.vue'),
    },
    {
      path: '/account',
      name: 'account',
      component: () => import('@/views/AccountView.vue'),
    },
    {
      path: '/workspaces/:workspaceId',
      name: 'workspace-detail',
      component: () => import('@/views/WorkspaceDetailView.vue'),
    },
    {
      path: '/workspaces/:workspaceId/projects',
      name: 'projects',
      component: () => import('@/views/ProjectListView.vue'),
    },
    {
      path: '/workspaces/:workspaceId/audit',
      name: 'audit',
      component: () => import('@/views/AuditLogView.vue'),
    },
    {
      path: '/workspaces/:workspaceId/projects/:projectId',
      name: 'project-detail',
      component: () => import('@/views/ProjectDetailView.vue'),
    },
    {
      path: '/workspaces/:workspaceId/documents',
      name: 'documents',
      component: () => import('@/views/DocumentsView.vue'),
    },
    {
      path: '/workspaces/:workspaceId/search',
      name: 'search',
      component: () => import('@/views/SearchView.vue'),
    },
    {
      path: '/invitations/accept',
      name: 'accept-invitation',
      component: () => import('@/views/AcceptInvitationView.vue'),
    },
    {
      path: '/403',
      name: 'forbidden',
      component: () => import('@/views/ForbiddenView.vue'),
    },
    {
      path: '/404',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
    },
    {
      path: '/:pathMatch(.*)*',
      component: () => import('@/views/NotFoundView.vue'),
    },
  ],
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  // 首次导航前尝试用 Refresh Cookie 恢复会话
  await auth.bootstrap()
  if (to.name === 'home') {
    return { name: auth.isAuthenticated ? 'workspaces' : 'welcome' }
  }
  if (!to.meta.public && !auth.isAuthenticated) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && auth.isAuthenticated) {
    return { name: 'workspaces' }
  }
  return true
})

export default router
