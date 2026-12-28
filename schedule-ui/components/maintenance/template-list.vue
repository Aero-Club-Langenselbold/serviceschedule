<template>
  <div class="space-y-6">
    <section v-for="group in groups" :key="group.category?.id ?? 'none'" :data-template-group="group.category?.id ?? 'none'" :style="taskCategoryStyle(group.category)">
      <div v-if="categories.length" class="mb-2 flex items-center gap-2">
        <h2 class="flex items-center gap-1.5 font-semibold text-highlighted">
          <span class="size-3 rounded-full" :class="group.category ? 'bg-(--category-500)' : 'bg-accented'" />{{ group.category?.name ?? $t('maintenance.taskCategories.without') }}
        </h2>
        <span class="text-sm text-muted">{{ group.items.length }}</span>
        <UButton
          v-if="group.category" class="ms-auto" size="sm" color="neutral" variant="ghost" icon="i-lucide-plus"
          :aria-label="$t('maintenance.taskCategories.addInCategory', { name: group.category.name })" data-add-in-category @click="emit('add', group.category.id)"
        />
      </div>
      <ul class="divide-y divide-default overflow-hidden rounded-xl border border-default bg-default" :class="{ 'border-l-4 border-l-(--category-500)': group.category }">
        <li v-for="template in group.items" :key="template.id" class="flex items-start gap-3 p-4">
          <div class="min-w-0 flex-1 space-y-1.5">
            <div class="flex flex-wrap items-center gap-2">
              <span class="font-medium text-highlighted">{{ template.title }}</span>
              <UBadge v-if="template.level" :color="levelColor(template.level)" variant="outline" size="sm">{{ levelLabel(template.level) }}</UBadge>
            </div>
            <p v-if="template.description" class="line-clamp-2 text-sm text-muted">{{ template.description }}</p>
            <p class="flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted">
              <slot name="applies" :template="template" />
              <span v-if="template.durationMinutes" class="inline-flex items-center gap-1"><UIcon name="i-lucide-clock" class="size-3.5" />{{ formatDuration(template.durationMinutes) }}</span>
              <span class="inline-flex items-center gap-1"><UIcon name="i-lucide-list-checks" class="size-3.5" />{{ $t('maintenance.templates.steps', template.checklist.length) }}</span>
              <a
                v-for="(link, index) in template.documents" :key="index" :href="link.url" target="_blank" rel="noopener noreferrer" data-testid="template-document"
                class="inline-flex items-center gap-1 text-primary hover:underline"
              ><UIcon name="i-lucide-file-text" class="size-3.5" />{{ link.title ?? $t('maintenance.documents.open') }}</a>
            </p>
            <p v-if="template.prerequisites.length" class="flex items-start gap-1 text-xs text-muted" data-template-prerequisites>
              <UIcon name="i-lucide-list-ordered" class="size-3.5 shrink-0" />{{ $t('maintenance.templates.after', { templates: template.prerequisites.map(other => other.title).join(', ') }) }}
            </p>
          </div>
          <div class="flex shrink-0 gap-1">
            <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('maintenance.templates.edit')" @click="emit('edit', template)" />
            <ConfirmationDialog
              variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
              :tooltip="$t('maintenance.templates.delete')" :modal-title="$t('maintenance.templates.deleteConfirm')"
              :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => emit('remove', template)"
            />
          </div>
        </li>
      </ul>
    </section>
  </div>
</template>

<script lang="ts" setup>
import type { TaskCategory, TaskTemplate } from '~/types/maintenance'

/** The templates of the maintenance or of the activities, grouped by category; what they apply to comes from the page (`applies`). */
const props = defineProps<{ templates: TaskTemplate[], categories: TaskCategory[] }>()
const emit = defineEmits<{ edit: [template: TaskTemplate], add: [taskCategoryId: string], remove: [template: TaskTemplate] }>()

const { levelLabel, levelColor, formatDuration } = useMaintenance()

// the templates of a category together, in the order of the categories, the ones without last
const groups = computed(() => props.categories.length ? groupByTaskCategory(props.templates, props.categories) : [{ category: null, items: props.templates }])
</script>
