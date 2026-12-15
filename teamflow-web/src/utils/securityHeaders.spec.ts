import { existsSync, readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { describe, expect, it } from 'vitest'

function repoFile(relativePath: string): string {
  let directory = process.cwd()
  for (let depth = 0; depth < 5; depth++) {
    const candidate = resolve(directory, relativePath)
    if (existsSync(candidate)) {
      return candidate
    }
    directory = dirname(directory)
  }
  throw new Error(`无法从测试目录定位 ${relativePath}`)
}

const nginxConfig = readFileSync(repoFile('deploy/nginx/default.conf'), 'utf8')

describe('nginx security headers', () => {
  it('sets a restrictive CSP and basic browser security headers', () => {
    expect(nginxConfig).toContain('add_header Content-Security-Policy')
    expect(nginxConfig).toContain("default-src 'self'")
    expect(nginxConfig).toContain("script-src 'self'")
    expect(nginxConfig).toContain("object-src 'none'")
    expect(nginxConfig).toContain("frame-ancestors 'none'")
    expect(nginxConfig).toContain("script-src 'self';")
    expect(nginxConfig).toContain("img-src 'self' data: blob: https:;")
    expect(nginxConfig).toContain("connect-src 'self' ws: wss:;")
    expect(nginxConfig).toContain('add_header X-Content-Type-Options "nosniff"')
    expect(nginxConfig).toContain('add_header X-Frame-Options "DENY"')
    expect(nginxConfig).toContain('add_header Referrer-Policy')
  })
})
