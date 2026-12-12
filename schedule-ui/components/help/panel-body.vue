<template>
  <div ref="root">
    <div class="mb-4 flex flex-wrap gap-2">
      <UButton v-if="topic" icon="i-lucide-list" :label="$t('help.overview')" color="neutral" variant="outline" size="sm" data-help-overview @click="panel.topic = ''" />
      <!-- not on a kiosk tablet: the second tab would stay signed in after signing out in the first -->
      <UButton
        v-if="!isKiosk" :to="topic ? `/help/${topic.id}` : '/help'" target="_blank" icon="i-lucide-external-link" :label="$t('help.openPage')"
        color="neutral" variant="ghost" size="sm" data-help-page
      />
    </div>
    <HelpContent v-if="topic" :topic="topic" id-prefix="help-panel-" in-panel />
    <HelpOverview v-else in-panel />
  </div>
</template>

<script lang="ts" setup>
// Loaded with the first "?" only, as it brings the texts of every topic along.
const emit = defineEmits<{ title: [title: string] }>()

const { t } = useI18n()
const { isKiosk } = storeToRefs(useUserStore())
const panel = useHelpPanel()
const { find } = useHelpTopics()
const topic = computed(() => find(panel.value.topic))
const root = ref<HTMLElement | null>(null)

watchEffect(() => emit('title', topic.value?.title ?? t('help.title')))

// the section asked for, else the top of the topic
const scroll = () => scrollToHelp(root.value, panel.value.anchor && `help-panel-${panel.value.anchor}`)
watch(() => [panel.value.topic, panel.value.anchor], scroll)
onMounted(scroll)
</script>
