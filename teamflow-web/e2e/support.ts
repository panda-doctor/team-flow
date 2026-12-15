import { expect, test as base, type APIRequestContext, type Page } from '@playwright/test'

export { expect }
export const API = 'http://127.0.0.1:8080'
export const PASSWORD = 'Password123'

export type WorkspaceRole = 'ADMIN' | 'MANAGER' | 'MEMBER' | 'VIEWER'

export interface CleanupState {
  workspaceId: number | null
  ownerToken: string | null
}

/** 每条 E2E 用例独立清理自己创建的工作区；即使测试失败也会在 fixture finally 中执行。 */
export const test = base.extend<{ cleanup: CleanupState }>({
  cleanup: async ({ request }, use) => {
    const state: CleanupState = { workspaceId: null, ownerToken: null }
    try {
      await use(state)
    } finally {
      if (state.workspaceId !== null && state.ownerToken) {
        try {
          const cleanup = await request.delete(`${API}/api/workspaces/${state.workspaceId}`, {
            headers: { Authorization: `Bearer ${state.ownerToken}` },
          })
          if (![204, 404].includes(cleanup.status())) {
            console.warn(`E2E cleanup returned ${cleanup.status()}`)
          }
        } catch (error) {
          console.warn(`E2E cleanup failed: ${String(error)}`)
        }
      }
    }
  },
})

export async function apiLogin(request: APIRequestContext, email: string): Promise<string> {
  const response = await request.post(`${API}/api/auth/login`, { data: { email, password: PASSWORD } })
  expect(response.ok(), `login ${email}`).toBeTruthy()
  const body = await response.json()
  return body.data.accessToken as string
}

export async function apiRegister(request: APIRequestContext, email: string, displayName: string): Promise<void> {
  const response = await request.post(`${API}/api/auth/register`, {
    data: { email, password: PASSWORD, displayName },
  })
  expect(response.status(), `register ${email}`).toBe(201)
}

export async function uiLogin(page: Page, email: string): Promise<void> {
  await page.goto('/login')
  await page.getByPlaceholder('user@example.com').fill(email)
  await page.getByPlaceholder('请输入密码').fill(PASSWORD)
  await page.getByRole('button', { name: '登录', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces/)
}

export async function uiRegister(page: Page, email: string, name: string): Promise<void> {
  await page.goto('/register')
  await page.getByPlaceholder('user@example.com').fill(email)
  await page.getByPlaceholder('显示名称').fill(name)
  await page.getByPlaceholder('至少 8 位，含字母和数字').fill(PASSWORD)
  await page.getByPlaceholder('再次输入密码').fill(PASSWORD)
  await page.getByRole('button', { name: '注册', exact: true }).click()
  await expect(page).toHaveURL(/\/workspaces/)
}

export async function createWorkspaceViaApi(
  request: APIRequestContext,
  ownerToken: string,
  name: string,
): Promise<number> {
  const response = await request.post(`${API}/api/workspaces`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
    data: { name },
  })
  expect(response.status(), `create workspace ${name}`).toBe(201)
  return (await response.json()).data.id as number
}

export async function addMemberViaApi(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  memberEmail: string,
  memberToken: string,
  role: WorkspaceRole,
): Promise<void> {
  const invitation = await request.post(`${API}/api/workspaces/${workspaceId}/invitations`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
    data: { email: memberEmail, role },
  })
  expect(invitation.status(), `invite ${memberEmail}`).toBe(201)
  const token = (await invitation.json()).data.token as string
  const accepted = await request.post(`${API}/api/invitations/accept`, {
    headers: { Authorization: `Bearer ${memberToken}` },
    data: { token },
  })
  expect(accepted.status(), `accept invitation ${memberEmail}`).toBe(200)
}

export async function createProjectViaApi(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  name: string,
): Promise<number> {
  const response = await request.post(`${API}/api/workspaces/${workspaceId}/projects`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
    data: { name },
  })
  expect(response.status(), `create project ${name}`).toBe(201)
  return (await response.json()).data.id as number
}

export async function createTaskViaApi(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  projectId: number,
  title: string,
): Promise<number> {
  const response = await request.post(
    `${API}/api/workspaces/${workspaceId}/projects/${projectId}/tasks`,
    {
      headers: { Authorization: `Bearer ${ownerToken}` },
      data: { title },
    },
  )
  expect(response.status(), `create task ${title}`).toBe(201)
  return (await response.json()).data.id as number
}

export async function createDocumentViaApi(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  title: string,
  contentMd = '',
): Promise<number> {
  const response = await request.post(`${API}/api/workspaces/${workspaceId}/documents`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
    data: { title, contentMd },
  })
  expect(response.status(), `create document ${title}`).toBe(201)
  return (await response.json()).data.id as number
}

export async function memberRoleViaApi(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  email: string,
): Promise<string | undefined> {
  const response = await request.get(`${API}/api/workspaces/${workspaceId}/members`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
  })
  expect(response.status(), `list members ${workspaceId}`).toBe(200)
  const members = (await response.json()).data as Array<{ email: string; role: string }>
  return members.find((member) => member.email === email)?.role
}

export async function documentContentViaApi(
  request: APIRequestContext,
  ownerToken: string,
  workspaceId: number,
  documentId: number,
): Promise<string> {
  const response = await request.get(`${API}/api/workspaces/${workspaceId}/documents/${documentId}`, {
    headers: { Authorization: `Bearer ${ownerToken}` },
  })
  expect(response.status(), `get document ${documentId}`).toBe(200)
  return (await response.json()).data.contentMd as string
}
