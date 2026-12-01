<template>
  <div class="rounded-xl border border-default bg-default p-4" :data-statistics-tile="id">
    <p class="text-sm text-muted">{{ label }}</p>
    <p class="mt-1 text-2xl font-semibold tabular-nums text-highlighted">{{ value }}</p>
    <p v-if="hint" class="mt-1 text-xs text-muted">{{ hint }}</p>
  </div>
</template>

<script lang="ts" setup>
/** A key figure of the statistics page. */
defineProps<{
  id: string
  label: string
  value: string | number
  hint?: string
}>()
</script>
