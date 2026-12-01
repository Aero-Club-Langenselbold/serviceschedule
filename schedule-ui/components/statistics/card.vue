<template>
  <section class="rounded-xl border border-default bg-default p-4" :data-statistics-card="id">
    <header class="mb-3 flex flex-wrap items-start justify-between gap-2">
      <div>
        <h3 class="font-semibold text-highlighted">{{ title }}</h3>
        <p v-if="description" class="text-sm text-muted">{{ description }}</p>
      </div>
      <slot name="actions" />
    </header>
    <slot />
  </section>
</template>

<script lang="ts" setup>
/** A chart or table of the statistics page with title and explanation. */
defineProps<{
  id: string
  title: string
  description?: string
}>()
</script>
