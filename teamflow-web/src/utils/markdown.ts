/** Markdown 渲染边界：文档原文按 Markdown 存储，所有展示必须经过本函数消毒。 */
import DOMPurify from 'dompurify'
import { marked } from 'marked'

const FORBIDDEN_TAGS = [
  'style',
  'iframe',
  'object',
  'embed',
  'form',
  'input',
  'button',
  'select',
  'textarea',
]

export function renderMarkdown(source: string): string {
  const html = marked.parse(source || '') as string
  return DOMPurify.sanitize(html, {
    FORBID_TAGS: FORBIDDEN_TAGS,
    FORBID_ATTR: ['style'],
  }) as string
}
