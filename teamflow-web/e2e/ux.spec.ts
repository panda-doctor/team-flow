import { apiLogin, apiRegister, createProjectViaApi, createTaskViaApi, createWorkspaceViaApi, expect, test, uiLogin } from './support'
import type { APIRequestContext } from '@playwright/test'
import type { CleanupState } from './support'

async function setupBoard(request: APIRequestContext, cleanup: CleanupState) {
  const suffix = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`
  const email = `e2e-ux-${suffix}@example.com`
  await apiRegister(request, email, 'UX Owner E2E')
  const token = await apiLogin(request, email)
  const workspaceId = await createWorkspaceViaApi(request, token, `E2E 体验团队 ${suffix}`)
  cleanup.workspaceId = workspaceId
  cleanup.ownerToken = token
  const projectId = await createProjectViaApi(request, token, workspaceId, '体验项目')
  await createTaskViaApi(request, token, workspaceId, projectId, '键盘任务')
  return { email, workspaceId, projectId }
}

test('任务看板支持键盘移动与响应式宽度', async ({ browser, request, cleanup }) => {
  const setup = await setupBoard(request, cleanup)
  const context = await browser.newContext()
  const page = await context.newPage()
  await uiLogin(page, setup.email)
  await page.goto(`/workspaces/${setup.workspaceId}/projects/${setup.projectId}`)

  const card = page.locator('.card').filter({ hasText: '键盘任务' })
  await expect(card).toBeVisible()
  await expect(card).toHaveAttribute('tabindex', '0')
  await expect(card).toHaveAttribute('aria-keyshortcuts', 'Alt+ArrowLeft Alt+ArrowRight')
  await card.dispatchEvent('dragstart')
  await card.dispatchEvent('dragend')
  await page.locator('.column').filter({ hasText: '进行中' }).dispatchEvent('drop')
  await page.waitForTimeout(200)
  await expect(page.locator('.column').filter({ hasText: '待办' })
    .locator('.card').filter({ hasText: '键盘任务' })).toBeVisible()
  await card.focus()
  await page.keyboard.press('Alt+ArrowRight')
  await expect(page.locator('.column').filter({ hasText: '进行中' })
    .locator('.card').filter({ hasText: '键盘任务' })).toBeVisible()

  for (const width of [375, 768, 1440]) {
    await page.setViewportSize({ width, height: 900 })
    await expect.poll(async () => page.evaluate(
      () => document.documentElement.scrollWidth - window.innerWidth,
    )).toBeLessThanOrEqual(1)
  }
  await page.setViewportSize({ width: 375, height: 900 })
  expect(await page.locator('.board-scroll').evaluate((element) => element.scrollWidth > element.clientWidth))
    .toBe(true)
  await context.close()
})
