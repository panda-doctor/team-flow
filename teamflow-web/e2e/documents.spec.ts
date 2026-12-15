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
  documentContentViaApi,
  expect,
  test,
  uiLogin,
  type CleanupState,
} from './support'

interface DocumentSetup {
  ownerEmail: string
  ownerToken: string
  bobEmail: string
  workspaceId: number
  projectId: number
  taskId: number
  documentId: number
}

async function setupDocumentWorkspace(
  request: APIRequestContext,
  cleanup: CleanupState,
): Promise<DocumentSetup> {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const ownerEmail = `e2e-doc-owner-${suffix}@example.com`
  const bobEmail = `e2e-doc-member-${suffix}@example.com`
  await apiRegister(request, ownerEmail, 'Document Owner E2E')
  await apiRegister(request, bobEmail, 'Document Member E2E')
  const ownerToken = await apiLogin(request, ownerEmail)
  const bobToken = await apiLogin(request, bobEmail)
  const workspaceId = await createWorkspaceViaApi(request, ownerToken, `E2E 文档团队 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = ownerToken
  await addMemberViaApi(request, ownerToken, workspaceId, bobEmail, bobToken, 'MEMBER')
  const projectId = await createProjectViaApi(request, ownerToken, workspaceId, '文档项目')
  const taskId = await createTaskViaApi(request, ownerToken, workspaceId, projectId, '文档关联任务')
  const documentId = await createDocumentViaApi(
    request,
    ownerToken,
    workspaceId,
    '协作文档',
    '# 初始内容',
  )
  return { ownerEmail, ownerToken, bobEmail, workspaceId, projectId, taskId, documentId }
}

async function taskDocumentIds(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  taskId: number,
): Promise<number[]> {
  const response = await request.get(`${API}/api/workspaces/${workspaceId}/tasks/${taskId}/documents`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
  })
  expect(response.status()).toBe(200)
  const documents = (await response.json()).data as Array<{ id: number }>
  return documents.map((document) => document.id)
}

test('文档中心可通过 UI 创建并检索文档', async ({ browser, request, cleanup }) => {
  const setup = await setupDocumentWorkspace(request, cleanup)
  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, setup.ownerEmail)
  await page.goto(`/workspaces/${setup.workspaceId}/documents`)
  await page.getByRole('button', { name: '新建文档' }).click()
  await page.getByPlaceholder('文档标题').fill('界面文档')
  await page.getByPlaceholder('使用 Markdown 编写内容…').fill('# 上线步骤\n界面检索关键词')
  await page.getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.locator('.doc-item').filter({ hasText: '界面文档' })).toBeVisible()
  await page.goto(`/workspaces/${setup.workspaceId}/search`)
  await page.getByPlaceholder(/输入关键词/).fill('界面检索关键词')
  await page.getByRole('button', { name: '搜索', exact: true }).click()
  await expect(page.locator('.result-title').filter({ hasText: '界面文档' })).toBeVisible()
  await page.locator('.result-title').filter({ hasText: '界面文档' }).click()
  await expect(page).toHaveURL(new RegExp(`/workspaces/${setup.workspaceId}/documents\\?documentId=`))
  await expect(page.locator('.preview')).toContainText('界面检索关键词')
  await context.close()
})

test('文档中心随实时事件刷新列表', async ({ browser, request, cleanup }) => {
  const setup = await setupDocumentWorkspace(request, cleanup)
  const ownerContext = await browser.newContext()
  const memberContext = await browser.newContext()
  const ownerPage = await ownerContext.newPage()
  const memberPage = await memberContext.newPage()
  await uiLogin(ownerPage, setup.ownerEmail)
  await uiLogin(memberPage, setup.bobEmail)
  await ownerPage.goto(`/workspaces/${setup.workspaceId}/documents`)
  await memberPage.goto(`/workspaces/${setup.workspaceId}/documents`)
  await expect(memberPage.getByText('实时已连接')).toBeVisible()

  await ownerPage.getByRole('button', { name: '新建文档' }).click()
  await ownerPage.getByPlaceholder('文档标题').fill('实时协作文档')
  await ownerPage.getByPlaceholder('使用 Markdown 编写内容…').fill('# 实时内容')
  await ownerPage.getByRole('button', { name: '保存', exact: true }).click()
  await expect(ownerPage.locator('.doc-item').filter({ hasText: '实时协作文档' })).toBeVisible()
  await expect(memberPage.locator('.doc-item').filter({ hasText: '实时协作文档' })).toBeVisible()
  await ownerContext.close()
  await memberContext.close()
})

test('任务关联文档标题可点击打开文档页', async ({ browser, request, cleanup }) => {
  const setup = await setupDocumentWorkspace(request, cleanup)
  const link = await request.post(
    `${API}/api/workspaces/${setup.workspaceId}/tasks/${setup.taskId}/documents/${setup.documentId}`,
    { headers: { Authorization: `Bearer ${setup.ownerToken}` } },
  )
  expect(link.status()).toBe(200)
  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, setup.ownerEmail)
  await page.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)
  await page.locator('.card').filter({ hasText: '文档关联任务' })
    .getByRole('button', { name: '评论' }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '关联文档' }).last()
  const linkedTitle = drawer.locator('.linked-item').filter({ hasText: '协作文档' }).getByRole('link')
  await expect(linkedTitle).toBeVisible()
  await linkedTitle.click()
  await expect(page).toHaveURL(new RegExp(`/workspaces/${setup.workspaceId}/documents\\?documentId=`))
  await expect(page.locator('.preview')).toContainText('初始内容')
  await context.close()
})

test('文档冲突保留本地草稿，用户确认后用本地草稿覆盖', async ({ browser, request, cleanup }) => {
  const setup = await setupDocumentWorkspace(request, cleanup)
  const ownerContext = await browser.newContext()
  const bobContext = await browser.newContext()
  const ownerPage = await ownerContext.newPage()
  const bobPage = await bobContext.newPage()
  await Promise.all([uiLogin(ownerPage, setup.ownerEmail), uiLogin(bobPage, setup.bobEmail)])
  await Promise.all([
    ownerPage.goto(`/workspaces/${setup.workspaceId}/documents`),
    bobPage.goto(`/workspaces/${setup.workspaceId}/documents`),
  ])
  const docItem = '.doc-item'
  await expect(ownerPage.locator(docItem).filter({ hasText: '协作文档' })).toBeVisible()
  await expect(bobPage.locator(docItem).filter({ hasText: '协作文档' })).toBeVisible()
  await ownerPage.locator(docItem).filter({ hasText: '协作文档' }).click()
  await bobPage.locator(docItem).filter({ hasText: '协作文档' }).click()
  await ownerPage.getByRole('button', { name: '编辑', exact: true }).click()
  await bobPage.getByRole('button', { name: '编辑', exact: true }).click()
  const ownerEditor = ownerPage.getByPlaceholder('使用 Markdown 编写内容…')
  const bobEditor = bobPage.getByPlaceholder('使用 Markdown 编写内容…')
  await ownerEditor.fill('# Owner 已保存')
  await bobEditor.fill('# Bob 的本地草稿')
  await ownerPage.getByRole('button', { name: '保存', exact: true }).click()
  await expect(ownerPage.locator('.preview')).toContainText('Owner 已保存')
  await bobPage.getByRole('button', { name: '保存', exact: true }).click()
  await expect(bobPage.locator('.conflict-alert')).toBeVisible()
  await expect(bobEditor).toHaveValue('# Bob 的本地草稿')
  await bobPage.getByRole('button', { name: '用本地草稿覆盖' }).click()
  await expect(bobPage.locator('.conflict-alert')).toHaveCount(0)
  await expect(bobPage.locator('.preview')).toContainText('Bob 的本地草稿')
  expect(await documentContentViaApi(request, setup.ownerToken, setup.workspaceId, setup.documentId))
    .toContain('Bob 的本地草稿')
  await ownerContext.close()
  await bobContext.close()
})

test('任务评论抽屉可以关联并解除工作区文档', async ({ browser, request, cleanup }) => {
  const setup = await setupDocumentWorkspace(request, cleanup)
  const context = await browser.newContext()
  const page = await context.newPage()
  const bobContext = await browser.newContext()
  const bobPage = await bobContext.newPage()
  await uiLogin(page, setup.ownerEmail)
  await page.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)
  await uiLogin(bobPage, setup.bobEmail)
  await bobPage.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)
  await expect(bobPage.getByText('实时已连接')).toBeVisible()
  const card = page.locator('.card').filter({ hasText: '文档关联任务' })
  await expect(card).toBeVisible()
  await card.getByRole('button', { name: '评论' }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '关联文档' }).last()
  await expect(drawer).toBeVisible()
  await expect(drawer.getByText('暂无关联文档')).toBeVisible()
  const bobCard = bobPage.locator('.card').filter({ hasText: '文档关联任务' })
  await bobCard.getByRole('button', { name: '评论' }).click()
  const bobDrawer = bobPage.locator('.el-drawer').filter({ hasText: '关联文档' }).last()
  await expect(bobDrawer.getByText('暂无关联文档')).toBeVisible()
  await drawer.locator('.el-select').click()
  await page.locator('.el-select-dropdown__item:visible').filter({ hasText: '协作文档' }).click()
  await drawer.getByRole('button', { name: '关联', exact: true }).click()
  const linkedItem = drawer.locator('.linked-item').filter({ hasText: '协作文档' })
  await expect(linkedItem).toBeVisible()
  await expect(bobDrawer.locator('.linked-item').filter({ hasText: '协作文档' })).toBeVisible()
  expect(await taskDocumentIds(request, setup.ownerToken, setup.workspaceId, setup.taskId))
    .toContain(setup.documentId)
  await linkedItem.getByRole('button', { name: '解除', exact: true }).click()
  await expect(drawer.getByText('暂无关联文档')).toBeVisible()
  await expect(bobDrawer.getByText('暂无关联文档')).toBeVisible()
  expect(await taskDocumentIds(request, setup.ownerToken, setup.workspaceId, setup.taskId))
    .not.toContain(setup.documentId)
  await context.close()
  await bobContext.close()
})

test('归档项目下任务、评论和文档关联入口只读，恢复后重新可用', async ({ browser, request, cleanup }) => {
  const setup = await setupDocumentWorkspace(request, cleanup)
  const auth = { Authorization: `Bearer ${setup.ownerToken}` }
  const workspaceApi = `${API}/api/workspaces/${setup.workspaceId}`
  const projectPath = `${workspaceApi}/projects/${setup.projectId}`
  const linkResponse = await request.post(
    `${workspaceApi}/tasks/${setup.taskId}/documents/${setup.documentId}`,
    { headers: auth },
  )
  expect(linkResponse.status()).toBe(200)
  const commentResponse = await request.post(`${workspaceApi}/tasks/${setup.taskId}/comments`, {
    headers: auth,
    data: { content: '归档项目评论' },
  })
  expect(commentResponse.status()).toBe(201)
  const commentId = (await commentResponse.json()).data.id as number

  const archive = await request.put(projectPath, {
    headers: auth,
    data: { name: '文档项目', status: 'ARCHIVED' },
  })
  expect(archive.status()).toBe(200)
  const blockedLink = await request.post(
    `${workspaceApi}/tasks/${setup.taskId}/documents/${setup.documentId}`,
    { headers: auth },
  )
  expect(blockedLink.status()).toBe(409)
  const blockedUnlink = await request.delete(
    `${workspaceApi}/tasks/${setup.taskId}/documents/${setup.documentId}`,
    { headers: auth },
  )
  expect(blockedUnlink.status()).toBe(409)
  const blockedCommentDelete = await request.delete(
    `${workspaceApi}/tasks/${setup.taskId}/comments/${commentId}`,
    { headers: auth },
  )
  expect(blockedCommentDelete.status()).toBe(409)

  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, setup.ownerEmail)
  await page.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)
  const card = page.locator('.card').filter({ hasText: '文档关联任务' })
  await expect(card).toBeVisible()
  await expect(page.getByRole('button', { name: '新建任务' })).toHaveCount(0)
  await expect(card.getByRole('button', { name: '编辑', exact: true })).toHaveCount(0)
  await card.getByRole('button', { name: '评论' }).click()
  const drawer = page.locator('.el-drawer').filter({ hasText: '关联文档' }).last()
  await expect(drawer).toBeVisible()
  await expect(drawer.getByPlaceholder('写下评论…')).toHaveCount(0)
  await expect(drawer.getByText('项目已归档，评论只读')).toBeVisible()
  await expect(drawer.getByText('归档项目评论')).toBeVisible()
  await expect(drawer.locator('.linked-item').filter({ hasText: '协作文档' })).toBeVisible()
  await expect(drawer.getByRole('button', { name: '关联', exact: true })).toHaveCount(0)
  await expect(drawer.getByRole('button', { name: '解除', exact: true })).toHaveCount(0)
  await expect(drawer.getByRole('button', { name: '删除', exact: true })).toHaveCount(0)

  const restore = await request.put(projectPath, {
    headers: auth,
    data: { name: '文档项目', status: 'ACTIVE' },
  })
  expect(restore.status()).toBe(200)
  await page.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)
  await expect(page.getByRole('button', { name: '新建任务' })).toBeVisible()
  await page.locator('.card').filter({ hasText: '文档关联任务' })
    .getByRole('button', { name: '评论' }).click()
  const activeDrawer = page.locator('.el-drawer').filter({ hasText: '关联文档' }).last()
  await expect(activeDrawer.getByPlaceholder('写下评论…')).toBeVisible()
  await expect(activeDrawer.getByRole('button', { name: '关联', exact: true })).toBeVisible()
  await expect(activeDrawer.getByRole('button', { name: '解除', exact: true })).toBeVisible()
  await expect(activeDrawer.getByRole('button', { name: '删除', exact: true })).toBeVisible()
  await context.close()
})
