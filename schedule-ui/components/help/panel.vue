<template>
  <USlideover v-model:open="panel.open" :title="title" :ui="{ content: 'max-w-xl', header: 'pr-14' }" data-help-panel>
    <template #body>
      <LazyHelpPanelBody v-if="panel.open" @title="title = $event" />
    </template>
  </USlideover>
</template>

<script lang="ts" setup>
const { t } = useI18n()
const panel = useHelpPanel()
const title = ref(t('help.title'))

// a link in the help led to another page
const route = useRoute()
watch(() => route.path, () => {
  panel.value.open = false
})
</script>
