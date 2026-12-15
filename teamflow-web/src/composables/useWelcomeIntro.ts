import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { usePrefersReducedMotion } from './usePrefersReducedMotion'

const INTRO_KEY = 'teamflow.welcome.intro.seen'
const HERO_DELAY = 900
const FADE_DELAY = 1150

function hasSeenIntro(): boolean {
  try {
    return window.sessionStorage.getItem(INTRO_KEY) === '1'
  } catch {
    return false
  }
}

function markIntroSeen(): void {
  try {
    window.sessionStorage.setItem(INTRO_KEY, '1')
  } catch {
    // 无痕模式或禁用存储时忽略，仅影响动画重复次数
  }
}

/**
 * 品牌开场动画的时序控制：同一标签页只播放一次；减少动态效果、带锚点进入时跳过。
 * 动画本身全部由 CSS 完成，这里只负责阶段切换与清理定时器。
 */
export function useWelcomeIntro() {
  const reduced = usePrefersReducedMotion()
  const anchorEntry = typeof window !== 'undefined' && window.location.hash.length > 0
  const shouldPlay = !reduced.value && !anchorEntry && !hasSeenIntro()
  const overlayVisible = ref(shouldPlay)
  const heroReady = ref(!shouldPlay)
  let heroTimer: ReturnType<typeof setTimeout> | null = null
  let fadeTimer: ReturnType<typeof setTimeout> | null = null
  let listening = false

  function clearTimers(): void {
    if (heroTimer !== null) {
      clearTimeout(heroTimer)
      heroTimer = null
    }
    if (fadeTimer !== null) {
      clearTimeout(fadeTimer)
      fadeTimer = null
    }
  }

  function detachKeydown(): void {
    if (listening) {
      window.removeEventListener('keydown', onKeydown)
      listening = false
    }
  }

  function skipIntro(): void {
    if (!overlayVisible.value) {
      return
    }
    clearTimers()
    detachKeydown()
    heroReady.value = true
    overlayVisible.value = false
  }

  function onKeydown(event: KeyboardEvent): void {
    if (event.key === 'Escape') {
      skipIntro()
    }
  }

  function start(): void {
    if (!shouldPlay) {
      return
    }
    markIntroSeen()
    window.addEventListener('keydown', onKeydown)
    listening = true
    heroTimer = setTimeout(() => {
      heroTimer = null
      heroReady.value = true
    }, HERO_DELAY)
    fadeTimer = setTimeout(() => {
      fadeTimer = null
      detachKeydown()
      overlayVisible.value = false
    }, FADE_DELAY)
  }

  onMounted(start)

  watch(reduced, (value) => {
    if (value) {
      skipIntro()
    }
  })

  onBeforeUnmount(() => {
    clearTimers()
    detachKeydown()
  })

  return { overlayVisible, heroReady, skipIntro }
}
