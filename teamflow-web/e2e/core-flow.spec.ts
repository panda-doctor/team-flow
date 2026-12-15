import {
  PASSWORD,
  apiLogin,
  apiRegister,
  expect,
  test,
  uiRegister,
} from './support'

test('核心业务闭环：注册/邀请/看板/评论与通知', async ({ browser, request, cleanup }) => {
  const suffix = Date.now()
  const aliceEmail = `e2e-a-${suffix}@example.com`
  const bobEmail = `e2e-b-${suffix}@example.com`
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
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = await apiLogin(request, aliceEmail)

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
  await expect(bobPage).toHaveURL(/\/invitations\/accept#token=/)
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
  const aliceCard = alicePage.locator('.card').filter({ hasText: 'E2E 任务 A' })
  const inProgressColumn = alicePage.locator('.column').filter({ hasText: '进行中' })
  await aliceCard.dragTo(inProgressColumn)
  await expect(bobPage.locator('.column').filter({ hasText: '进行中' }).locator('.card').filter({ hasText: 'E2E 任务 A' }))
    .toBeVisible({ timeout: 15_000 })

  // 6. B 发表评论，A 收到通知
  await bobPage.locator('.card').filter({ hasText: 'E2E 任务 A' }).getByRole('button', { name: '评论' }).click()
  await bobPage.getByPlaceholder('写下评论…').fill('E2E realtime comment')
  await bobPage.getByRole('button', { name: '发送' }).click()
  await expect(bobPage.getByText('E2E realtime comment')).toBeVisible()
  // Alice 先行收到 INVITATION_ACCEPTED，随后再收到评论通知；等到未读数变为 2 再打开抽屉
  await expect(alicePage.locator('.el-badge__content')).toHaveText('2', { timeout: 15_000 })
  await alicePage.getByRole('button', { name: '通知' }).click()
  await expect(alicePage.getByText(/发表了评论/)).toBeVisible()

  await aliceContext.close()
  await bobContext.close()
})
