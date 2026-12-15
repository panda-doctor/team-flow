import {
  API,
  addMemberViaApi,
  apiLogin,
  apiRegister,
  createProjectViaApi,
  createTaskViaApi,
  createWorkspaceViaApi,
  expect,
  test,
  uiLogin,
} from './support'

test('通知超过首屏 30 条后可以加载更多', async ({ browser, request, cleanup }) => {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const ownerEmail = `e2e-notify-owner-${suffix}@example.com`
  const memberEmail = `e2e-notify-member-${suffix}@example.com`
  await apiRegister(request, ownerEmail, 'Notify Owner E2E')
  await apiRegister(request, memberEmail, 'Notify Member E2E')
  const ownerToken = await apiLogin(request, ownerEmail)
  const memberToken = await apiLogin(request, memberEmail)
  const workspaceId = await createWorkspaceViaApi(request, ownerToken, `E2E 通知团队 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = ownerToken
  await addMemberViaApi(request, ownerToken, workspaceId, memberEmail, memberToken, 'MEMBER')
  const projectId = await createProjectViaApi(request, ownerToken, workspaceId, '通知项目')
  const taskId = await createTaskViaApi(request, ownerToken, workspaceId, projectId, '通知任务')

  for (let index = 0; index < 30; index++) {
    const comment = await request.post(`${API}/api/workspaces/${workspaceId}/tasks/${taskId}/comments`, {
      headers: { Authorization: `Bearer ${memberToken}` },
      data: { content: `通知测试评论 ${index}` },
    })
    expect(comment.status()).toBe(201)
  }
  const ownerAuth = { Authorization: `Bearer ${ownerToken}` }
  await expect.poll(async () => {
    const listed = await request.get(`${API}/api/notifications?page=0&size=100`, { headers: ownerAuth })
    if (!listed.ok()) {
      return 0
    }
    return (await listed.json()).data.total as number
  }, { timeout: 25_000 }).toBe(31)

  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, ownerEmail)
  await expect(page.locator('.el-badge__content')).toHaveText('31', { timeout: 15_000 })
  await page.getByRole('button', { name: '通知', exact: true }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '通知' }).last()
  await expect(drawer).toBeVisible()
  await expect(drawer.locator('.notification')).toHaveCount(30)
  await expect(drawer.getByRole('button', { name: '加载更多' })).toBeVisible()
  await drawer.getByRole('button', { name: '加载更多' }).click()
  await expect(drawer.locator('.notification')).toHaveCount(31)
  await expect(drawer.getByRole('button', { name: '加载更多' })).toHaveCount(0)
  await expect(page.locator('.el-badge__content')).toHaveText('31')
  await context.close()
})

test('通知抽屉打开时实时刷新新通知', async ({ browser, request, cleanup }) => {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const ownerEmail = `e2e-notify-live-owner-${suffix}@example.com`
  const memberEmail = `e2e-notify-live-member-${suffix}@example.com`
  await apiRegister(request, ownerEmail, 'Notify Live Owner E2E')
  await apiRegister(request, memberEmail, 'Bob Notify E2E')
  const ownerToken = await apiLogin(request, ownerEmail)
  const memberToken = await apiLogin(request, memberEmail)
  const workspaceId = await createWorkspaceViaApi(request, ownerToken, `E2E 实时通知 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = ownerToken
  const invitation = await request.post(`${API}/api/workspaces/${workspaceId}/invitations`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
    data: { email: memberEmail, role: 'MEMBER' },
  })
  expect(invitation.status()).toBe(201)
  const inviteToken = (await invitation.json()).data.token as string

  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, ownerEmail)
  await expect(page.getByText('实时已连接')).toBeVisible()
  await page.getByRole('button', { name: '通知', exact: true }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '通知' }).last()
  await expect(drawer.getByText('暂无通知')).toBeVisible()

  const accepted = await request.post(`${API}/api/invitations/accept`, {
    headers: { Authorization: `Bearer ${memberToken}` },
    data: { token: inviteToken },
  })
  expect(accepted.status()).toBe(200)
  await expect(drawer.getByText(/Bob Notify E2E 已接受邀请并加入工作区/))
    .toBeVisible({ timeout: 15_000 })
  await expect(page.locator('.el-badge__content')).toHaveText('1')
  await context.close()
})

test('通知已读操作失败时展示错误提示', async ({ browser, request, cleanup }) => {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const ownerEmail = `e2e-notify-fail-owner-${suffix}@example.com`
  const memberEmail = `e2e-notify-fail-member-${suffix}@example.com`
  await apiRegister(request, ownerEmail, 'Notify Fail Owner E2E')
  await apiRegister(request, memberEmail, 'Notify Fail Member E2E')
  const ownerToken = await apiLogin(request, ownerEmail)
  const memberToken = await apiLogin(request, memberEmail)
  const workspaceId = await createWorkspaceViaApi(request, ownerToken, `E2E 通知失败 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = ownerToken
  await addMemberViaApi(request, ownerToken, workspaceId, memberEmail, memberToken, 'MEMBER')
  const ownerAuth = { Authorization: `Bearer ${ownerToken}` }
  await expect.poll(async () => {
    const listed = await request.get(`${API}/api/notifications?page=0&size=10`, { headers: ownerAuth })
    if (!listed.ok()) {
      return 0
    }
    return (await listed.json()).data.total as number
  }, { timeout: 25_000 }).toBe(1)

  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, ownerEmail)
  await page.getByRole('button', { name: '通知', exact: true }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '通知' }).last()
  await expect(drawer.locator('.notification')).toHaveCount(1)
  await page.route(/\/api\/notifications\/\d+\/read$/, (route) => route.fulfill({
    status: 500,
    contentType: 'application/json',
    body: JSON.stringify({ code: 'INTERNAL_ERROR', message: '模拟标记已读失败' }),
  }))
  await page.route(/\/api\/notifications\/read-all$/, (route) => route.fulfill({
    status: 500,
    contentType: 'application/json',
    body: JSON.stringify({ code: 'INTERNAL_ERROR', message: '模拟全部已读失败' }),
  }))
  await drawer.getByRole('button', { name: '标记已读' }).click()
  await expect(page.getByText('模拟标记已读失败')).toBeVisible()
  await drawer.getByRole('button', { name: '全部已读' }).click()
  await expect(page.getByText('模拟全部已读失败')).toBeVisible()
  await context.close()
})
