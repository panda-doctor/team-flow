import type { APIRequestContext } from '@playwright/test'
import {
  API,
  addMemberViaApi,
  apiLogin,
  apiRegister,
  createDocumentViaApi,
  createProjectViaApi,
  createTaskViaApi,
  createWorkspaceViaApi,
  expect,
  memberRoleViaApi,
  test,
  uiLogin,
  type CleanupState,
} from './support'

interface CollaborationSetup {
  ownerEmail: string
  ownerToken: string
  bobEmail: string
  bobToken: string
  carolEmail: string
  carolToken: string
  workspaceId: number
  projectId: number
  documentId: number
}

async function setupCollaboration(
  request: APIRequestContext,
  cleanup: CleanupState,
): Promise<CollaborationSetup> {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const ownerEmail = `e2e-owner-${suffix}@example.com`
  const bobEmail = `e2e-member-${suffix}@example.com`
  const carolEmail = `e2e-viewer-${suffix}@example.com`
  const ownerToken = await apiRegisterAndLogin(request, ownerEmail, 'Owner E2E')
  const bobToken = await apiRegisterAndLogin(request, bobEmail, 'Bob E2E')
  const carolToken = await apiRegisterAndLogin(request, carolEmail, 'Carol E2E')
  const workspaceId = await createWorkspaceViaApi(request, ownerToken, `E2E 权限团队 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = ownerToken
  await addMemberViaApi(request, ownerToken, workspaceId, bobEmail, bobToken, 'MEMBER')
  await addMemberViaApi(request, ownerToken, workspaceId, carolEmail, carolToken, 'VIEWER')
  const projectId = await createProjectViaApi(request, ownerToken, workspaceId, '权限项目')
  await createTaskViaApi(request, ownerToken, workspaceId, projectId, '权限任务')
  const documentId = await createDocumentViaApi(request, ownerToken, workspaceId, '权限文档', '# 权限')
  return {
    ownerEmail,
    ownerToken,
    bobEmail,
    bobToken,
    carolEmail,
    carolToken,
    workspaceId,
    projectId,
    documentId,
  }
}

async function apiRegisterAndLogin(
  request: APIRequestContext,
  email: string,
  displayName: string,
): Promise<string> {
  await apiRegister(request, email, displayName)
  return apiLogin(request, email)
}

test('角色管理、VIEWER 只读与审计入口', async ({ browser, request, cleanup }) => {
  const setup = await setupCollaboration(request, cleanup)
  const ownerContext = await browser.newContext()
  const ownerPage = await ownerContext.newPage()
  await uiLogin(ownerPage, setup.ownerEmail)
  await ownerPage.goto(`/workspaces/${setup.workspaceId}`)
  await expect(ownerPage.getByRole('heading', { name: /E2E 权限团队/ })).toBeVisible()
  await expect(ownerPage.getByRole('button', { name: '审计日志' })).toBeVisible()
  await expect(ownerPage.getByRole('button', { name: '编辑资料' })).toBeVisible()

  // OWNER 在成员表把 Bob 从 MEMBER 调整为 ADMIN
  const bobRow = ownerPage.getByRole('row').filter({ hasText: setup.bobEmail })
  await expect(bobRow).toBeVisible()
  await bobRow.locator('.el-select').click()
  await ownerPage.locator('.el-select-dropdown__item:visible').filter({ hasText: /^ADMIN$/ }).click()
  await expect.poll(
    () => memberRoleViaApi(request, setup.ownerToken, setup.workspaceId, setup.bobEmail),
    { message: 'Bob 的角色应更新为 ADMIN' },
  ).toBe('ADMIN')

  // 被提升者重新登录后能看到管理入口
  const bobContext = await browser.newContext()
  const bobPage = await bobContext.newPage()
  await uiLogin(bobPage, setup.bobEmail)
  await bobPage.goto(`/workspaces/${setup.workspaceId}`)
  await expect(bobPage.getByRole('button', { name: '邀请成员' })).toBeVisible()
  await expect(bobPage.getByRole('button', { name: '删除工作区' })).toHaveCount(0)

  // VIEWER 看不到新建任务，直接调用写接口也得到 403
  const carolContext = await browser.newContext()
  const carolPage = await carolContext.newPage()
  await uiLogin(carolPage, setup.carolEmail)
  await carolPage.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)
  await expect(carolPage.locator('.card').filter({ hasText: '权限任务' })).toBeVisible()
  await expect(carolPage.getByRole('button', { name: '新建任务' })).toHaveCount(0)
  const denied = await request.post(
    `${API}/api/workspaces/${setup.workspaceId}/projects/${setup.projectId}/tasks`,
    {
      headers: { Authorization: `Bearer ${setup.carolToken}` },
      data: { title: 'viewer forbidden' },
    },
  )
  expect(denied.status()).toBe(403)
  const forbiddenAudit = await request.get(
    `${API}/api/workspaces/${setup.workspaceId}/audit-logs?page=0&size=20`,
    { headers: { Authorization: `Bearer ${setup.carolToken}` } },
  )
  expect(forbiddenAudit.status()).toBe(403)
  await carolPage.goto(`/workspaces/${setup.workspaceId}/audit`)
  await expect(carolPage.getByText('403', { exact: true })).toBeVisible()
  await expect(carolPage.getByText(/只有工作区 OWNER 或 ADMIN/)).toBeVisible()
  await carolPage.goto('/this-route-does-not-exist')
  await expect(carolPage.getByText('404', { exact: true })).toBeVisible()

  await ownerPage.goto(`/workspaces/${setup.workspaceId}/projects/999999999`)
  await expect(ownerPage.getByText('404', { exact: true })).toBeVisible()
  await ownerPage.goto(`/workspaces/${setup.workspaceId}`)

  // OWNER 审计页和账号页
  await ownerPage.getByRole('button', { name: '审计日志' }).click()
  await expect(ownerPage.getByRole('heading', { name: '审计日志' })).toBeVisible()
  await expect(ownerPage.getByText('DOCUMENT_CREATED').first()).toBeVisible()
  const sessionsResponse = ownerPage.waitForResponse((response) => (
    response.url().endsWith('/api/users/sessions') && response.ok()
  ))
  await ownerPage.goto('/account')
  await sessionsResponse
  await expect(ownerPage.getByRole('heading', { name: '账号与安全' })).toBeVisible()
  await expect(ownerPage.locator('.el-card__header').filter({ hasText: '登录会话' })).toBeVisible()

  await ownerContext.close()
  await bobContext.close()
  await carolContext.close()
})

test('服务端撤销会话后，实时连接失效并回到登录页', async ({ browser, request, cleanup }) => {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const email = `e2e-401-${suffix}@example.com`
  await apiRegister(request, email, 'Expired E2E')
  const ownerToken = await apiLogin(request, email)
  const workspaceId = await createWorkspaceViaApi(request, ownerToken, `E2E 会话 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = ownerToken

  const context = await browser.newContext()
  const page = await context.newPage()
  const loginResponsePromise = page.waitForResponse((response) => (
    response.url().endsWith('/api/auth/login') && response.request().method() === 'POST'
  ))
  await uiLogin(page, email)
  const loginResponse = await loginResponsePromise
  expect(loginResponse.ok()).toBeTruthy()
  const accessToken = (await loginResponse.json()).data.accessToken as string
  await expect(page.getByText('实时已连接')).toBeVisible()

  // 模拟另一个标签页/设备在服务端注销当前会话族；浏览器内存中的 Access Token 保持不变。
  // 在页面内发起 fetch，确保浏览器中的 HttpOnly refresh Cookie 随 logout 请求发送。
  const logoutStatus = await page.evaluate(async (token) => {
    const csrfResponse = await fetch('/api/auth/csrf', { credentials: 'include' })
    const csrfBody = await csrfResponse.json()
    const response = await fetch('/api/auth/logout', {
      method: 'POST',
      credentials: 'include',
      headers: {
        Authorization: `Bearer ${token}`,
        'X-XSRF-TOKEN': csrfBody.data.token as string,
      },
    })
    return response.status
  }, accessToken)
  expect(logoutStatus).toBe(204)

  await expect(page).toHaveURL(/\/login/)
  await expect(page.getByRole('button', { name: '登录', exact: true })).toBeVisible()
  await context.close()
})

test('单次 401 触发刷新并重试成功，不丢失当前页面', async ({ browser, request, cleanup }) => {
  const setup = await setupCollaboration(request, cleanup)
  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, setup.ownerEmail)

  let forcedOnce = false
  await page.route('**/api/users/me', async (route) => {
    if (!forcedOnce && route.request().method() === 'GET') {
      forcedOnce = true
      await route.fulfill({
        status: 401,
        contentType: 'application/json',
        body: JSON.stringify({ code: 'UNAUTHORIZED', message: 'forced 401 for refresh test' }),
      })
      return
    }
    await route.continue()
  })

  await page.getByRole('link', { name: /账号与安全/ }).click()
  await expect(page).toHaveURL(/\/account/)
  await expect(page.getByRole('heading', { name: '账号与安全' })).toBeVisible()
  await expect.poll(() => forcedOnce).toBe(true)
  await expect(page.locator('.el-card__header').filter({ hasText: '登录会话' })).toBeVisible()
  await expect(page.getByRole('button', { name: '登录', exact: true })).toHaveCount(0)
  await context.close()
})
