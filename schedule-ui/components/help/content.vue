<script lang="ts" setup>
import { NuxtLink, UIcon } from '#components'
import type { VNodeChild } from 'vue'
import { plainInline } from '~/help/markdown'
import type { HelpBlock, HelpInline, HelpList, HelpTopic } from '~/types/help'

// Renders a topic as elements (no raw HTML). In the panel, links to other topics stay in it.
const props = withDefaults(defineProps<{ topic: HelpTopic, idPrefix?: string, inPanel?: boolean }>(), { idPrefix: '' })

const { t } = useI18n()
const { language, isListed } = useHelpTopics()
const { uses } = useClubsStore()
const router = useRouter()
const { isKiosk, isLoggedIn } = storeToRefs(useUserStore())
const operation = useKioskOperation()
const panel = useHelpPanel()

const link = (to: string, children: VNodeChild) => {
  const attributes = { class: 'font-medium text-primary underline underline-offset-2 print:text-default print:no-underline' }
  if (to.startsWith('help:')) {
    const { topic, anchor } = parseHelpTarget(to.slice('help:'.length))
    if (!isListed(topic)) {
      // not readable without signing in, or about something the club does not use
      return children
    }
    if (props.inPanel) {
      return h('button', { type: 'button', ...attributes, class: `${attributes.class} cursor-pointer text-left`, onClick: () => {
        panel.value = { open: true, topic, anchor }
      } }, [children])
    }
    return h(NuxtLink, { to: `/help/${topic}${anchor ? `#${anchor}` : ''}`, ...attributes }, () => children)
  }
  if (!isLoggedIn.value || (isKiosk.value && !isKioskPath(to, operation.value)) || !uses(...router.resolve(to).meta.modules ?? [])) {
    return children
  }
  return h(NuxtLink, { to, ...attributes }, () => children)
}

const inline = (parts: HelpInline[]): VNodeChild[] => parts.map(part => {
  switch (part.type) {
    case 'text': return part.text
    case 'code': return h('code', { class: 'rounded bg-elevated px-1 py-0.5 text-sm' }, part.text)
    case 'strong': return h('strong', { class: 'font-semibold text-highlighted' }, inline(part.children))
    // as it stands on the button or menu entry
    case 'label': return h('span', { 'class': 'font-medium text-highlighted', 'data-help-label': '' }, t(part.key))
    case 'link': return link(part.to, inline(part.children))
  }
})

const list = (block: HelpList): VNodeChild => h(block.ordered ? 'ol' : 'ul', {
  class: `${block.ordered ? 'list-decimal' : 'list-disc'} space-y-1.5 pl-6 marker:text-muted`
}, block.items.map(item => h('li', [...inline(item.children), item.list ? h('div', { class: 'mt-1.5' }, [list(item.list)]) : null])))

const render = (block: HelpBlock): VNodeChild => {
  switch (block.type) {
    case 'heading': return h(block.level === 2 ? 'h2' : 'h3', {
      id: `${props.idPrefix}${block.id}`,
      class: `${props.inPanel ? 'scroll-mt-2' : 'scroll-mt-24'} font-semibold text-highlighted break-after-avoid ${block.level === 2 ? 'pt-4 text-xl' : 'pt-2 text-base'}`
    }, inline(block.children))
    case 'paragraph': return h('p', inline(block.children))
    case 'note': return h('div', { class: 'flex gap-3 rounded-lg border border-info/25 bg-info/10 p-3 text-sm break-inside-avoid' }, [
      h(UIcon, { name: 'i-lucide-info', class: 'mt-0.5 size-4 shrink-0 text-info' }), h('p', inline(block.children))
    ])
    case 'image': return h('img', {
      src: `/help/${language.value}/${block.src}`, alt: plainInline(block.alt, key => t(key)),
      class: 'max-h-[36rem] max-w-full rounded-lg border border-default break-inside-avoid'
    })
    case 'list': return list(block)
  }
}

const Content = () => h('div', { 'class': 'max-w-prose space-y-4 leading-relaxed text-default', 'data-help-content': props.topic.id }, [
  h('p', { class: 'text-muted' }, props.topic.summary), ...props.topic.blocks.map(render)
])
</script>

<template>
  <Content />
</template>
