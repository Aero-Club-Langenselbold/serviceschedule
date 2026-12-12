<template>
  <component
    :is="inPanel ? 'button' : NuxtLink" v-bind="inPanel ? { type: 'button' } : { to: `/help/${topic.id}` }"
    class="block h-full w-full cursor-pointer rounded-xl border border-default bg-default p-4 text-left hover:border-primary/50"
    :data-help-topic="topic.id" @click="open"
  >
    <span class="flex flex-wrap items-center gap-2">
      <span class="font-medium text-highlighted">{{ topic.title }}</span>
      <UBadge v-if="topic.audience !== 'member'" color="neutral" variant="subtle" size="sm" :label="$t(`help.audiences.${topic.audience}`)" />
    </span>
    <span class="mt-1 block text-sm text-muted">{{ text }}</span>
  </component>
</template>

<script lang="ts" setup>
import { NuxtLink } from '#components'
import type { HelpTopic } from '~/types/help'

const props = defineProps<{ topic: HelpTopic, text: string, inPanel?: boolean }>()
const panel = useHelpPanel()

const open = () => {
  if (props.inPanel) {
    panel.value = { open: true, topic: props.topic.id, anchor: null }
  }
}
</script>
