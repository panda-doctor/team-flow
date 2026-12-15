import { apiRegister, expect, test, uiLogin } from './support'

const BASE = 'http://localhost:5173'

async function skipIntro(page: import('@playwright/test').Page): Promise<void> {
  await page.addInitScript(() => sessionStorage.setItem('teamflow.welcome.intro.seen', '1'))
}

test.describe('产品欢迎页', () => {
  test('首次访问播放开场动画，刷新后跳过并尊重 reduced-motion', async ({ browser }) => {
    const context = await browser.newContext({ viewport: { width: 1280, height: 800 } })
    const page = await context.newPage()
    const pageErrors: string[] = []
    page.on('pageerror', (error) => pageErrors.push(error.message))

    await page.goto(`${BASE}/welcome`, { waitUntil: 'domcontentloaded' })
    await page.waitForSelector('.wf-intro', { state: 'visible', timeout: 15_000 })
    await page.locator('.wf-intro').click()
    await page.waitForSelector('.wf-intro', { state: 'detached', timeout: 5_000 })
    expect(await page.evaluate(() => sessionStorage.getItem('teamflow.welcome.intro.seen'))).toBe('1')
    await expect(page.locator('#wf-hero-title')).toContainText('让团队协作')

    await page.reload({ waitUntil: 'domcontentloaded' })
    await page.waitForSelector('#top', { state: 'visible', timeout: 15_000 })
    await expect(page.locator('.wf-intro')).toHaveCount(0)
    expect(pageErrors).toEqual([])
    await context.close()

    const reducedContext = await browser.newContext({
      viewport: { width: 1280, height: 800 },
      reducedMotion: 'reduce',
    })
    const reducedPage = await reducedContext.newPage()
    await reducedPage.goto(`${BASE}/welcome`, { waitUntil: 'domcontentloaded' })
    await reducedPage.waitForSelector('#top', { state: 'visible', timeout: 15_000 })
    await expect(reducedPage.locator('.wf-intro')).toHaveCount(0)
    await expect(reducedPage.locator('#wf-hero-title')).toBeVisible()
    await reducedContext.close()
  })

  test('主导航、Mega Menu 与功能演示可交互', async ({ page }) => {
    await skipIntro(page)
    const pageErrors: string[] = []
    page.on('pageerror', (error) => pageErrors.push(error.message))
    await page.goto('/welcome')
    await expect(page.locator('#wf-hero-title')).toBeVisible()

    await page.getByRole('button', { name: '核心功能' }).hover()
    const panel = page.locator('#wf-mega-panel')
    await expect(panel).toBeVisible()
    await panel.getByRole('link', { name: 'Kanban 看板' }).hover()
    await expect(panel).toBeVisible()
    await panel.getByRole('link', { name: 'Kanban 看板' }).click()
    await expect(page.locator('#wf-feature-tab-kanban')).toHaveAttribute('aria-selected', 'true')
    await expect(page).toHaveURL(/#features$/)
    await expect.poll(async () => page.locator('#features').evaluate(
      (element) => Math.round(element.getBoundingClientRect().top),
    )).toBeLessThanOrEqual(110)
    await expect(panel).toBeHidden()

    await page.locator('#wf-feature-tab-knowledge').click()
    await expect(page.locator('#wf-feature-panel')).toContainText('把项目经验沉淀为可检索的知识')
    await expect(page.locator('.knowledge-preview')).toBeVisible()
    await expect(page.locator('.project-preview')).toHaveCount(0)

    await page.locator('#wf-feature-tab-knowledge').focus()
    await page.keyboard.press('ArrowLeft')
    await expect(page.locator('#wf-feature-tab-realtime')).toHaveAttribute('aria-selected', 'true')
    await expect(page.locator('#wf-feature-panel')).toContainText('变化实时抵达，协作无需刷新')

    await page.getByRole('button', { name: '核心功能' }).press('Enter')
    await expect(panel).toBeVisible()
    await page.keyboard.press('Escape')
    await expect(panel).toBeHidden()

    await page.locator('.wf-nav__links').getByRole('link', { name: '使用指南' }).click()
    await expect(page).toHaveURL(/#guide$/)
    await expect.poll(async () => page.locator('#guide').evaluate(
      (element) => Math.round(element.getBoundingClientRect().top),
    )).toBeLessThanOrEqual(110)
    await expect(page.locator('.wf-nav__link.is-active')).toHaveText('使用指南')

    await page.locator('.wf-guide__step').nth(4).evaluate((element) => {
      element.scrollIntoView({ block: 'center' })
    })
    await expect.poll(async () => page.locator('.wf-guide__step.is-active').getAttribute('data-step-index'))
      .toBe('4')
    await expect(page.locator('.wf-guide__current-title')).toHaveText('开启协作')
    expect(pageErrors).toEqual([])
  })

  test('未登录 CTA 使用现有登录与注册路由', async ({ page }) => {
    await skipIntro(page)
    await page.goto('/welcome')

    await expect(page.getByRole('link', { name: '开始使用', exact: true })).toHaveAttribute('href', '/register')
    await expect(page.getByRole('link', { name: '免费开始使用', exact: true })).toHaveAttribute('href', '/register')
    await expect(page.locator('.wf-nav__login')).toHaveAttribute('href', '/login')

    await page.getByRole('link', { name: '开始使用', exact: true }).click()
    await expect(page).toHaveURL(/\/register$/)
    await page.goto('/welcome')
    await page.locator('.wf-nav__login').click()
    await expect(page).toHaveURL(/\/login$/)
    await expect(page.getByRole('button', { name: '登录', exact: true })).toBeVisible()
  })

  test('未登录访问根路径进入欢迎页而不是登录页', async ({ page }) => {
    await skipIntro(page)
    await page.goto('/')

    await expect(page).toHaveURL(/\/welcome$/)
    await expect(page.locator('#wf-hero-title')).toBeVisible()
    await expect(page.locator('.wf-nav__login')).toHaveAttribute('href', '/login')
  })

  test('已登录用户可浏览欢迎页并返回工作区', async ({ page, request }) => {
    const email = `e2e-welcome-${Date.now()}@example.com`
    await apiRegister(request, email, '欢迎页 E2E')
    await uiLogin(page, email)
    await page.evaluate(() => sessionStorage.setItem('teamflow.welcome.intro.seen', '1'))

    await page.goto('/welcome')
    await expect(page.getByRole('link', { name: '返回工作区' })).toBeVisible()
    await expect(page.getByRole('link', { name: '免费开始使用', exact: true })).toHaveCount(0)
    await expect(page.getByRole('link', { name: '开始使用', exact: true })).toHaveAttribute('href', '/workspaces')

    await page.getByRole('link', { name: '开始使用', exact: true }).click()
    await expect(page).toHaveURL(/\/workspaces$/)
    await expect(page.getByRole('heading', { name: '工作区', exact: true })).toBeVisible()
  })

  test('移动端菜单可点击展开，且各宽度无横向溢出', async ({ browser }) => {
    const context = await browser.newContext({ viewport: { width: 375, height: 812 } })
    const page = await context.newPage()
    await skipIntro(page)
    await page.goto(`${BASE}/welcome`)
    await expect(page.locator('#wf-hero-title')).toBeVisible()

    for (const width of [320, 375, 768, 1024, 1440]) {
      await page.setViewportSize({ width, height: 900 })
      await page.waitForTimeout(150)
      expect(await page.evaluate(
        () => document.documentElement.scrollWidth - window.innerWidth,
      )).toBeLessThanOrEqual(1)
    }

    await page.setViewportSize({ width: 375, height: 812 })
    const toggle = page.locator('.wf-nav__toggle')
    await expect(toggle).toBeVisible()
    await toggle.click()
    const panel = page.locator('#wf-mobile-menu')
    await expect(panel).toBeVisible()
    await panel.getByRole('button', { name: '核心功能' }).click()
    await expect(panel.getByRole('link', { name: '文档搜索' })).toBeVisible()
    await panel.getByRole('link', { name: '文档搜索' }).click()
    await expect(page.locator('.wf-mobile')).toHaveCount(0)
    await expect(page.locator('#wf-feature-tab-knowledge')).toHaveAttribute('aria-selected', 'true')
    await expect(page).toHaveURL(/#features$/)

    await toggle.click()
    await expect(panel).toBeVisible()
    await panel.getByRole('link', { name: '使用指南' }).click()
    await expect(page).toHaveURL(/#guide$/)
    await expect.poll(async () => page.locator('#guide').evaluate(
      (element) => Math.round(element.getBoundingClientRect().top),
    )).toBeLessThanOrEqual(110)

    await page.setViewportSize({ width: 320, height: 720 })
    await page.evaluate(() => window.scrollTo(0, 0))
    await expect(page.getByRole('link', { name: '开始使用', exact: true })).toBeVisible()
    await context.close()
  })
})
