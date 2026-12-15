import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'

interface ActiveSectionOptions {
  rootMargin?: string
}

/** 以视口中部一条横向扫描带判断当前所在区块，供导航栏高亮。 */
export function useActiveSection(ids: readonly string[], options: ActiveSectionOptions = {}) {
  const active = ref<string | null>(null)
  let observer: IntersectionObserver | null = null

  function setup(): void {
    if (typeof IntersectionObserver === 'undefined') {
      return
    }
    const targets = ids
      .map((id) => document.getElementById(id))
      .filter((element): element is HTMLElement => element !== null)
    if (targets.length === 0) {
      return
    }
    observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          active.value = entry.target.id
        }
      })
    }, { rootMargin: options.rootMargin ?? '-45% 0px -50% 0px', threshold: 0 })
    targets.forEach((target) => observer?.observe(target))
  }

  onMounted(() => {
    void nextTick(setup)
  })

  onBeforeUnmount(() => {
    observer?.disconnect()
    observer = null
  })

  return active
}
