<template>
  <AppPage :title="$t('events.title')" :description="$t('events.description')" width="md">
    <div class="rounded-xl border border-dashed border-default bg-default p-8 text-center" data-no-events>
      <UIcon name="i-lucide-calendar-x" class="mx-auto mb-2 size-8 text-dimmed" />
      <p class="font-medium text-highlighted">{{ $t('events.empty') }}</p>
      <p class="mt-1 text-sm text-muted">{{ $t('events.emptyHint') }}</p>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
// The events themselves follow with phase 2 of docs/veranstaltungen-plan.md.
definePageMeta({
  help: 'events/overview',
  modules: ['EVENTS'],
  middleware: ['authenticated']
})
</script>
