import { nextTick, onBeforeUnmount, onMounted, watch, type Ref } from 'vue'
import { usePrefersReducedMotion } from './usePrefersReducedMotion'

interface EntranceOptions {
  /** 需要触发入场的元素选择器。 */
  selector?: string
  rootMargin?: string
  threshold?: number
}

/**
 * 非首屏内容滚动入场：元素初始带 data-reveal，进入视口后加 is-visible。
 * 只触发一次；减少动态效果或缺少 IntersectionObserver 时直接全部显示。
 */
export function useEntranceAnimation(root: Ref<HTMLElement | null>, options: EntranceOptions = {}) {
  const reduced = usePrefersReducedMotion()
  const selector = options.selector ?? '[data-reveal]'
  const rootMargin = options.rootMargin ?? '0px 0px -8% 0px'
  const threshold = options.threshold ?? 0.12
  let observer: IntersectionObserver | null = null

  function revealAll(): void {
    root.value?.querySelectorAll<HTMLElement>(selector).forEach((element) => {
      element.classList.add('is-visible')
    })
  }

  function init(): void {
    const container = root.value
    if (!container) {
      return
    }
    if (reduced.value || typeof IntersectionObserver === 'undefined') {
      revealAll()
      return
    }
    observer?.disconnect()
    observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add('is-visible')
          observer?.unobserve(entry.target)
        }
      })
    }, { rootMargin, threshold })
    container.querySelectorAll<HTMLElement>(selector).forEach((element) => {
      observer?.observe(element)
    })
  }

  onMounted(() => {
    void nextTick(init)
  })

  watch(reduced, (value) => {
    if (value) {
      observer?.disconnect()
      observer = null
      revealAll()
    } else {
      void nextTick(init)
    }
  })

  onBeforeUnmount(() => {
    observer?.disconnect()
    observer = null
  })

  return { init, revealAll }
}
