import { expect, test, type APIRequestContext, type Page } from '@playwright/test'

const API = 'http://127.0.0.1:8080'
const PASSWORD = 'Password123'

async function apiLogin(request: APIRequestContext, email: string): Promise<string> {
  const response = await request.post(`${API}/api/auth/login`, { data: { email, password: PASSWORD } })
  expect(response.ok(), `login ${email}`).toBeTruthy()
  const body = await response.json()
  return body.data.accessToken as string
}

async function apiRegister(request: APIRequestContext, email: string, displayName: string): Promise<void> {
  const response = await request.post(`${API}/api/auth/register`, {
    data: { email, password: PASSWORD, displayName },
  })
  expect(response.status(), `register ${email}`).toBe(201)
}

async function uiLogin(page: Page, email: string): Promise<void> {
  await page.goto('/login')
  await page.getByPlaceholder('user@example.com').fill(email)
  await page.getByPlaceholder('请输入密码').fill(PASSWORD)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces/)
}

async function uiRegister(page: Page, email: string, name: string): Promise<void> {
  await page.goto('/register')
  await page.getByPlaceholder('user@example.com').fill(email)
  await page.getByPlaceholder('显示名称').fill(name)
  await page.getByPlaceholder('至少 8 位，含字母和数字').fill(PASSWORD)
  await page.getByPlaceholder('再次输入密码').fill(PASSWORD)
  await page.getByRole('button', { name: '注册', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces/)
}

test('核心业务闭环：注册/邀请/看板/评论/文档/检索/权限/审计', async ({ browser, request }) => {
  const suffix = Date.now()
  const aliceEmail = `e2e-a-${suffix}@example.com`
  const bobEmail = `e2e-b-${suffix}@example.com`
  const carolEmail = `e2e-c-${suffix}@example.com`
  const workspaceName = `E2E 团队 ${suffix}`

  // 1. A 通过 UI 注册并创建工作区
  const aliceContext = await browser.newContext()
  const alicePage = await aliceContext.newPage()
  await uiRegister(alicePage, aliceEmail, 'Alice E2E')
  await alicePage.getByRole('button', { name: '新建工作区' }).click()
  const createDialog = alicePage.locator('.el-dialog').filter({ hasText: '新建工作区' }).last()
  await createDialog.getByPlaceholder('例如：产品团队').fill(workspaceName)
  await createDialog.getByRole('button', { name: '创建', exact: true }).click()
  await expect(alicePage).toHaveURL(/\/workspaces\/\d+$/)
  await expect(alicePage.getByRole('heading', { name: workspaceName })).toBeVisible()

  // 2. 邀请 B
  const workspaceUrl = alicePage.url()
  const workspaceId = Number(workspaceUrl.split('/').pop())

  await alicePage.getByRole('button', { name: '邀请成员' }).click()
  const inviteDialog = alicePage.locator('.el-dialog').filter({ hasText: '邀请成员' }).last()
  await inviteDialog.getByPlaceholder('member@example.com').fill(bobEmail)
  await inviteDialog.getByRole('button', { name: '生成邀请' }).click()
  const inviteLinkLocator = inviteDialog.locator('.invite-link .link')
  await expect(inviteLinkLocator).toBeVisible()
  const inviteLink = (await inviteLinkLocator.innerText()).trim()
  await inviteDialog.getByRole('button', { name: '关闭' }).click()

  // 3. B 接受邀请（UI）
  await apiRegister(request, bobEmail, 'Bob E2E')
  const bobContext = await browser.newContext()
  const bobPage = await bobContext.newPage()
  await bobPage.goto(inviteLink)
  await expect(bobPage).toHaveURL(/\/login/)
  await bobPage.getByPlaceholder('user@example.com').fill(bobEmail)
  await bobPage.getByPlaceholder('请输入密码').fill(PASSWORD)
  await bobPage.getByRole('button', { name: '登录', exact: true }).click()
  await expect(bobPage).toHaveURL(/\/invitations\/.+\/accept/)
  await bobPage.getByRole('button', { name: '进入工作区' }).click()
  await expect(bobPage).toHaveURL(/\/workspaces\/\d+$/)

  // 4. A 创建项目与任务
  await alicePage.getByRole('button', { name: '项目', exact: true }).click()
  await alicePage.getByRole('button', { name: '新建项目' }).click()
  const projectDialog = alicePage.locator('.el-dialog').filter({ hasText: '新建项目' }).last()
  await projectDialog.locator('input').first().fill('E2E 项目')
  await projectDialog.getByRole('button', { name: '保存' }).click()
  await expect(alicePage.getByRole('cell', { name: 'E2E 项目' }).first()).toBeVisible()
  await alicePage.getByRole('button', { name: '看板', exact: true }).first().click()
  await expect(alicePage).toHaveURL(/\/workspaces\/\d+\/projects\/\d+$/)
  const boardUrl = alicePage.url()

  await alicePage.getByRole('button', { name: '新建任务' }).click()
  const taskDialog = alicePage.locator('.el-dialog').filter({ hasText: '新建任务' }).last()
  await taskDialog.locator('input').first().fill('E2E 任务 A')
  await taskDialog.getByRole('button', { name: '保存' }).click()
  await expect(alicePage.locator('.card').filter({ hasText: 'E2E 任务 A' })).toBeVisible()

  // 5. B 打开看板，A 同列/跨列拖拽，B 应实时看到状态变化
  await bobPage.goto(boardUrl)
  await expect(bobPage.locator('.card').filter({ hasText: 'E2E 任务 A' })).toBeVisible()
  await alicePage.evaluate(() => {
    const cards = Array.from(document.querySelectorAll('.card'))
    const card = cards.find((element) => element.textContent?.includes('E2E 任务 A'))
    const columns = Array.from(document.querySelectorAll('.column'))
    const target = columns.find((element) => element.textContent?.includes('进行中'))
    if (!card || !target) throw new Error('card or column not found')
    card.dispatchEvent(new Event('dragstart', { bubbles: true }))
    target.dispatchEvent(new Event('dragover', { bubbles: true, cancelable: true }))
    target.dispatchEvent(new Event('drop', { bubbles: true, cancelable: true }))
  })
  await expect(bobPage.locator('.column').filter({ hasText: '进行中' }).locator('.card').filter({ hasText: 'E2E 任务 A' }))
    .toBeVisible({ timeout: 15_000 })

  // 6. B 发表评论，A 收到通知
  await bobPage.locator('.card').filter({ hasText: 'E2E 任务 A' }).getByRole('button', { name: '评论' }).click()
  await bobPage.getByPlaceholder('写下评论…').fill('E2E realtime comment')
  await bobPage.getByRole('button', { name: '发送' }).click()
  await expect(bobPage.getByText('E2E realtime comment')).toBeVisible()
  await expect(alicePage.locator('.el-badge__content')).toBeVisible({ timeout: 15_000 })
  await alicePage.getByRole('button', { name: '通知' }).click()
  await expect(alicePage.getByText(/发表了评论/)).toBeVisible()

  // 7. 文档创建与检索
  await alicePage.goto(`/workspaces/${workspaceId}/documents`)
  await alicePage.getByRole('button', { name: '新建文档' }).click()
  await alicePage.getByPlaceholder('文档标题').fill('E2E 发布说明')
  await alicePage.getByPlaceholder('使用 Markdown 编写内容…').fill('# 上线步骤\nE2E 中文检索关键词')
  await alicePage.getByRole('button', { name: '保存', exact: true }).click()
  await expect(alicePage.locator('.doc-item').filter({ hasText: 'E2E 发布说明' })).toBeVisible()
  await alicePage.goto(`/workspaces/${workspaceId}/search`)
  await alicePage.getByPlaceholder(/输入关键词/).fill('检索关键词')
  await alicePage.getByRole('button', { name: '搜索', exact: true }).click()
  await expect(alicePage.locator('.result-title').filter({ hasText: 'E2E 发布说明' })).toBeVisible()

  // 8. VIEWER 只读：前端隐藏新建任务，后端 403
  await apiRegister(request, carolEmail, 'Carol E2E')
  const carolToken = await apiLogin(request, carolEmail)
  const aliceToken = await apiLogin(request, aliceEmail)
  const inviteResponse = await request.post(`${API}/api/workspaces/${workspaceId}/invitations`, {
    headers: { Authorization: `Bearer ${aliceToken}` },
    data: { email: carolEmail, role: 'VIEWER' },
  })
  expect(inviteResponse.status()).toBe(201)
  const invite = await inviteResponse.json()
  await request.post(`${API}/api/invitations/${invite.data.token}/accept`, {
    headers: { Authorization: `Bearer ${carolToken}` },
    data: {},
  })
  const carolContext = await browser.newContext()
  const carolPage = await carolContext.newPage()
  await uiLogin(carolPage, carolEmail)
  await carolPage.goto(boardUrl)
  await expect(carolPage.locator('.card').filter({ hasText: 'E2E 任务 A' })).toBeVisible()
  await expect(carolPage.getByRole('button', { name: '新建任务' })).toHaveCount(0)
  const projectPath = new URL(boardUrl).pathname
  const denied = await request.post(`${API}/api${projectPath}/tasks`, {
    headers: { Authorization: `Bearer ${carolToken}` },
    data: { title: 'viewer forbidden' },
  })
  expect([403, 404]).toContain(denied.status())

  // 9. 审计：OWNER 可读，MEMBER 403，包含文档创建记录
  const audit = await request.get(`${API}/api/workspaces/${workspaceId}/audit-logs?page=0&size=50`, {
    headers: { Authorization: `Bearer ${aliceToken}` },
  })
  expect(audit.status()).toBe(200)
  expect(await audit.text()).toContain('DOCUMENT_CREATED')
  const forbiddenAudit = await request.get(`${API}/api/workspaces/${workspaceId}/audit-logs`, {
    headers: { Authorization: `Bearer ${await apiLogin(request, bobEmail)}` },
  })
  expect(forbiddenAudit.status()).toBe(403)

  await aliceContext.close()
  await bobContext.close()
  await carolContext.close()
})
