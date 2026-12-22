<template>
  <span
    class="inline-flex max-w-full items-center gap-1 rounded-md bg-(--category-100) px-1.5 py-0.5 font-medium text-(--category-800) ring ring-(--category-200) ring-inset"
    :class="size === 'md' ? 'text-sm' : 'text-xs'" :style="taskCategoryStyle(category)"
  >
    <span class="size-2 shrink-0 rounded-full bg-(--category-500)" />
    <span class="truncate">{{ category.name }}</span>
    <slot />
  </span>
</template>

<script lang="ts" setup>
import type { TaskCategoryRef } from '~/types/maintenance'

/** The name of a task category in its colour (card, detail, templates page). */
withDefaults(defineProps<{ category: Pick<TaskCategoryRef, 'name' | 'color'>, size?: 'sm' | 'md' }>(), { size: 'sm' })
</script>
