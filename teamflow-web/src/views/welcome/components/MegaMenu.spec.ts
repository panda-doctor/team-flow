import { afterEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import MegaMenu from './MegaMenu.vue'

function mountMenu() {
  return mount(MegaMenu, { attachTo: document.body })
}

afterEach(() => {
  document.body.innerHTML = ''
})

describe('MegaMenu', () => {
  it('opens by click, emits the selected feature and closes with Escape', async () => {
    const wrapper = mountMenu()
    const trigger = wrapper.get('button.mega__trigger')

    expect(trigger.attributes('aria-expanded')).toBe('false')

    await trigger.trigger('click')
    expect(trigger.attributes('aria-expanded')).toBe('true')
    expect(wrapper.get('#wf-mega-panel').isVisible()).toBe(true)

    const items = wrapper.findAll('#wf-mega-panel a.mega__item')
    expect(items.length).toBe(12)
    await items[1]!.trigger('click')
    expect(wrapper.emitted('select')?.[0]).toEqual(['projects'])
    expect(trigger.attributes('aria-expanded')).toBe('false')

    await trigger.trigger('click')
    expect(trigger.attributes('aria-expanded')).toBe('true')
    await wrapper.trigger('keydown', { key: 'Escape' })
    expect(trigger.attributes('aria-expanded')).toBe('false')
    expect(document.activeElement).toBe(trigger.element)

    wrapper.unmount()
  })

  it('opens with ArrowDown and moves focus into the panel', async () => {
    const wrapper = mountMenu()
    const trigger = wrapper.get('button.mega__trigger')
    const triggerElement = trigger.element as HTMLElement
    triggerElement.focus()

    await trigger.trigger('keydown', { key: 'ArrowDown' })
    await wrapper.vm.$nextTick()

    expect(trigger.attributes('aria-expanded')).toBe('true')
    const firstItem = wrapper.get('#wf-mega-panel a.mega__item')
    expect(document.activeElement).toBe(firstItem.element)

    wrapper.unmount()
  })

  it('does not emit when the menu is already closed', async () => {
    const wrapper = mountMenu()
    await wrapper.trigger('keydown', { key: 'Escape' })
    expect(wrapper.emitted('select')).toBeUndefined()
    wrapper.unmount()
  })
})
