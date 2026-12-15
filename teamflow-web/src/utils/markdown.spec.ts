import { describe, expect, it } from 'vitest'
import { renderMarkdown } from '@/utils/markdown'

describe('renderMarkdown', () => {
  it('removes executable script, event handlers and raw form controls', () => {
    const html = renderMarkdown([
      '# Title',
      '<script>window.__xss = 1</script>',
      '<img src="x" onerror="window.__xss = 2">',
      '<iframe src="https://evil.example"></iframe>',
      '<form action="/x"><input></form>',
    ].join('\n\n'))

    expect(html).toContain('<h1>Title</h1>')
    expect(html.toLowerCase()).not.toContain('<script')
    expect(html.toLowerCase()).not.toContain('onerror')
    expect(html).not.toContain('window.__xss')
    expect(html.toLowerCase()).not.toContain('<iframe')
    expect(html.toLowerCase()).not.toContain('<form')
    expect(html.toLowerCase()).not.toContain('<input')
  })

  it('removes javascript links but keeps safe links', () => {
    const html = renderMarkdown('[bad](javascript:alert(1)) [good](https://example.com)')

    expect(html).not.toMatch(/javascript:/i)
    expect(html).toContain('href="https://example.com"')
  })
})
