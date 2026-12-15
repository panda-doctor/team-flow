function prefersReducedMotion(): boolean {
  return typeof window !== 'undefined'
    && typeof window.matchMedia === 'function'
    && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

function replaceHash(hash: string): void {
  const nextUrl = `${window.location.pathname}${window.location.search}${hash}`
  if (`${window.location.pathname}${window.location.search}${window.location.hash}` !== nextUrl) {
    window.history.replaceState(window.history.state, '', nextUrl)
  }
}

/** 页面内锚点滚动：尊重 reduced-motion，并把当前锚点写回地址栏便于分享。 */
export function scrollToSection(id: string): void {
  if (typeof document === 'undefined') {
    return
  }
  const target = document.getElementById(id)
  if (!target) {
    return
  }
  target.scrollIntoView({
    behavior: prefersReducedMotion() ? 'auto' : 'smooth',
    block: 'start',
  })
  replaceHash(`#${id}`)
}

export function scrollToTop(): void {
  if (typeof window === 'undefined') {
    return
  }
  window.scrollTo({
    top: 0,
    behavior: prefersReducedMotion() ? 'auto' : 'smooth',
  })
  replaceHash('')
}
