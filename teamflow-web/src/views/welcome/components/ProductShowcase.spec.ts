import { afterEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ProductShowcase from './ProductShowcase.vue'

afterEach(() => {
  document.body.innerHTML = ''
})

describe('ProductShowcase', () => {
  it('switches to a distinct preview through the tab buttons', async () => {
    const wrapper = mount(ProductShowcase, { props: { modelValue: 'projects' }, attachTo: document.body })
    const tabs = wrapper.findAll('[role="tab"]')

    expect(tabs.length).toBe(4)
    expect(wrapper.find('.project-preview').exists()).toBe(true)
    expect(wrapper.text()).toContain('项目，从立项到归档都有迹可循')

    await tabs[1]!.trigger('click')
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['kanban'])

    await wrapper.setProps({ modelValue: 'kanban' })
    expect(wrapper.find('.kanban-preview').exists()).toBe(true)
    expect(wrapper.text()).toContain('任务流向清晰，状态随时可追踪')
    expect(tabs[1]!.attributes('aria-selected')).toBe('true')

    await wrapper.setProps({ modelValue: 'knowledge' })
    expect(wrapper.find('.knowledge-preview').exists()).toBe(true)
    expect(wrapper.text()).toContain('把项目经验沉淀为可检索的知识')
  })

  it('supports roving keyboard navigation between tabs', async () => {
    const wrapper = mount(ProductShowcase, { props: { modelValue: 'projects' }, attachTo: document.body })
    const tabs = wrapper.findAll('[role="tab"]')
    await tabs[0]!.trigger('keydown', { key: 'ArrowRight' })
    await wrapper.vm.$nextTick()

    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['kanban'])
    expect(document.activeElement).toBe(tabs[1]!.element)

    await wrapper.setProps({ modelValue: 'kanban' })
    await wrapper.findAll('[role="tab"]')[1]!.trigger('keydown', { key: 'Home' })
    expect(wrapper.emitted('update:modelValue')?.[1]).toEqual(['projects'])
  })
})
