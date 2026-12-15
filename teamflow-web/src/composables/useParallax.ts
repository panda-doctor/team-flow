import { nextTick, onBeforeUnmount, onMounted, watch, type Ref } from 'vue'
import { usePrefersReducedMotion } from './usePrefersReducedMotion'

interface ParallaxOptions {
  selector?: string
  /** 移动端视差幅度衰减系数。 */
  mobileScale?: number
  /** 低性能设备视差幅度衰减系数。 */
  lowPowerScale?: number
}

interface ParallaxItem {
  element: HTMLElement
  amplitude: number
  top: number
  height: number
  offset: number
  visible: boolean
}

function parseAmplitude(value: string | undefined): number {
  const parsed = Number.parseFloat(value ?? '')
  return Number.isFinite(parsed) ? parsed : 0
}

/** 不使用 getBoundingClientRect，避免入场动画的 transform 污染位置计算。 */
function layoutTop(element: HTMLElement): number {
  let top = 0
  let node: HTMLElement | null = element
  while (node) {
    top += node.offsetTop
    node = node.offsetParent instanceof HTMLElement ? node.offsetParent : null
  }
  return top
}

function isLowPowerDevice(): boolean {
  const cores = navigator.hardwareConcurrency ?? 8
  const memory = (navigator as Navigator & { deviceMemory?: number }).deviceMemory ?? 8
  return cores <= 4 || memory <= 4
}

/**
 * 多图层视差：仅用一个 passive scroll 监听 + rAF，只更新 IntersectionObserver 标记为可见的层。
 * 位置使用 layout offset 预计算；transform 只写 translate3d，不触发布局。
 */
export function useParallax(root: Ref<HTMLElement | null>, options: ParallaxOptions = {}) {
  const reduced = usePrefersReducedMotion()
  const selector = options.selector ?? '[data-parallax]'
  let items: ParallaxItem[] = []
  let itemByElement = new Map<Element, ParallaxItem>()
  let observer: IntersectionObserver | null = null
  let frame = 0
  let resizeFrame = 0
  let enabled = false
  let mobile = false
  let lowPower = false

  function updateEnvironment(): void {
    mobile = typeof window.matchMedia === 'function'
      ? window.matchMedia('(max-width: 767px)').matches
      : window.innerWidth < 768
    lowPower = isLowPowerDevice()
  }

  function scale(): number {
    if (mobile) {
      return options.mobileScale ?? 0.4
    }
    if (lowPower) {
      return options.lowPowerScale ?? 0.6
    }
    return 1
  }

  function measure(): void {
    items.forEach((item) => {
      item.top = layoutTop(item.element)
      item.height = item.element.offsetHeight
    })
  }

  function apply(item: ParallaxItem, force = false): void {
    const viewportHeight = window.innerHeight
    const viewportCenter = window.scrollY + viewportHeight / 2
    const elementCenter = item.top + item.height / 2
    const halfRange = viewportHeight / 2 + item.height / 2
    const ratio = halfRange === 0
      ? 0
      : Math.max(-1, Math.min(1, (viewportCenter - elementCenter) / halfRange))
    const y = Math.round(ratio * item.amplitude * scale() * 100) / 100
    if (force || Math.abs(y - item.offset) > 0.05) {
      item.offset = y
      item.element.style.transform = `translate3d(0, ${y}px, 0)`
    }
  }

  function onScroll(): void {
    if (frame !== 0) {
      return
    }
    frame = window.requestAnimationFrame(() => {
      frame = 0
      items.forEach((item) => {
        if (item.visible) {
          apply(item)
        }
      })
    })
  }

  function onResize(): void {
    if (resizeFrame !== 0) {
      return
    }
    resizeFrame = window.requestAnimationFrame(() => {
      resizeFrame = 0
      updateEnvironment()
      measure()
      items.forEach((item) => {
        if (item.visible) {
          apply(item, true)
        }
      })
    })
  }

  function teardown(): void {
    if (!enabled) {
      return
    }
    enabled = false
    observer?.disconnect()
    observer = null
    window.removeEventListener('scroll', onScroll)
    window.removeEventListener('resize', onResize)
    if (frame !== 0) {
      window.cancelAnimationFrame(frame)
      frame = 0
    }
    if (resizeFrame !== 0) {
      window.cancelAnimationFrame(resizeFrame)
      resizeFrame = 0
    }
    items.forEach((item) => {
      item.offset = 0
      item.visible = false
      item.element.style.transform = ''
    })
  }

  function setup(): void {
    const container = root.value
    if (enabled || !container) {
      return
    }
    if (reduced.value || typeof IntersectionObserver === 'undefined') {
      teardown()
      return
    }
    updateEnvironment()
    items = Array.from(container.querySelectorAll<HTMLElement>(selector))
      .map((element) => ({
        element,
        amplitude: parseAmplitude(element.dataset.parallax),
        top: 0,
        height: 0,
        offset: 0,
        visible: false,
      }))
      .filter((item) => item.amplitude !== 0)
    if (items.length === 0) {
      return
    }
    itemByElement = new Map(items.map((item) => [item.element, item]))
    measure()
    observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        const item = itemByElement.get(entry.target)
        if (!item) {
          return
        }
        item.visible = entry.isIntersecting
        if (entry.isIntersecting) {
          apply(item, true)
        }
      })
    }, { rootMargin: '20% 0px 20% 0px', threshold: 0 })
    items.forEach((item) => observer?.observe(item.element))
    window.addEventListener('scroll', onScroll, { passive: true })
    window.addEventListener('resize', onResize)
    enabled = true
    onScroll()
  }

  onMounted(() => {
    void nextTick(setup)
  })

  watch(reduced, (value) => {
    if (value) {
      teardown()
    } else {
      void nextTick(setup)
    }
  })

  onBeforeUnmount(() => {
    teardown()
    items = []
    itemByElement.clear()
  })

  return { refresh: setup, destroy: teardown }
}
