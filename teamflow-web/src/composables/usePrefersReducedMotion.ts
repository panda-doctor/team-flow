import { onBeforeUnmount, onMounted, ref, type Ref } from 'vue'

const QUERY = '(prefers-reduced-motion: reduce)'

/** 跟随系统“减少动态效果”偏好；缺少 matchMedia 的环境（如测试）按未开启处理。 */
export function usePrefersReducedMotion(): Ref<boolean> {
  const query = typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia(QUERY)
    : null
  const prefersReduced = ref(query?.matches ?? false)

  function onChange(event: MediaQueryListEvent): void {
    prefersReduced.value = event.matches
  }

  onMounted(() => {
    if (!query) {
      return
    }
    if (typeof query.addEventListener === 'function') {
      query.addEventListener('change', onChange)
    } else {
      query.addListener(onChange)
    }
  })

  onBeforeUnmount(() => {
    if (!query) {
      return
    }
    if (typeof query.removeEventListener === 'function') {
      query.removeEventListener('change', onChange)
    } else {
      query.removeListener(onChange)
    }
  })

  return prefersReduced
}
