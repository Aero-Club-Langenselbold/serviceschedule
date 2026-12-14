<template>
  <div>
    <h1 class="text-2xl font-semibold tracking-tight text-highlighted">{{ $t('help.title') }}</h1>
    <p class="mt-1 mb-6 text-sm text-muted">{{ $t('help.description') }}</p>
    <HelpOverview />
  </div>
</template>

<script lang="ts" setup>
const { t } = useI18n()
useHead({ title: () => t('help.title') })

definePageMeta({
  layout: 'help',
  middleware: ['help']
})
</script>
