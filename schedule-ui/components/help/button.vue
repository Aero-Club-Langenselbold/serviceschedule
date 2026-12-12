<template>
  <UButton
    icon="i-lucide-circle-help" color="neutral" variant="ghost" :size="size" :class="{ 'mr-9 ml-auto shrink-0 max-lg:mr-12': dialog }"
    :aria-label="topic === undefined ? $t('help.open') : $t('help.openTopic')" :title="topic === undefined ? $t('help.open') : $t('help.openTopic')"
    :data-help="target" @click="show"
  />
</template>

<script lang="ts" setup>
// "?": opens the help next to the page. Without topic the one of the current page (header); dialogs and cards name
// theirs, with the section (topic="maintenance/defects#report"). `dialog`: in the #actions slot of a UModal, next to its
// close button.
const props = defineProps<{ topic?: string, dialog?: boolean, size?: 'md' | 'xl' }>()

const panel = useHelpPanel()
const page = usePageHelp()
const target = computed(() => props.topic ?? page.value)

const show = () => {
  panel.value = { open: true, ...parseHelpTarget(target.value) }
}
</script>
