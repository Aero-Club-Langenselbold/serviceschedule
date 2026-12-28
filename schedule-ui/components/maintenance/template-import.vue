<template>
  <UModal v-model:open="open" :title="$t('maintenance.board.importTemplates')" :description="boardLabel" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton :topic="eventId ? 'events/board#templates' : 'maintenance/board#templates'" dialog />
    </template>
    <template #body>
      <div v-if="loading" class="flex justify-center py-6"><UIcon name="i-lucide-loader-circle" class="size-6 animate-spin text-muted" /></div>
      <p v-else-if="!templates.length" class="rounded-xl border border-dashed border-default p-6 text-center text-muted">{{ $t(eventId ? 'events.board.noTemplates' : 'maintenance.import.empty') }}</p>
      <div v-else class="space-y-3">
        <div class="flex flex-wrap items-center justify-between gap-2">
          <p class="text-sm text-muted">{{ $t('maintenance.import.hint') }}</p>
          <UButton
            color="neutral" variant="link" size="sm" class="px-0" :disabled="!available.length"
            :label="allChosen ? $t('maintenance.import.none') : $t('maintenance.import.all')" @click="toggleAll"
          />
        </div>
        <!-- grouped by category: one tick takes over every template of a category -->
        <section
          v-for="group in groups" :key="group.category?.id ?? 'none'" class="overflow-hidden rounded-xl border border-default"
          :data-template-group="group.category?.id ?? 'none'"
        >
          <label
            v-if="showGroups" class="flex cursor-pointer items-center gap-3 px-3 py-2" :class="group.category ? 'bg-(--category-50)' : 'bg-elevated/60'"
            :style="taskCategoryStyle(group.category)"
          >
            <UCheckbox
              :model-value="groupState(group.items)" :disabled="!groupAvailable(group.items).length"
              :aria-label="$t('maintenance.import.allOfCategory', { name: group.category?.name ?? $t('maintenance.taskCategories.without') })"
              data-group-toggle @update:model-value="(value: boolean | 'indeterminate') => toggleGroup(group.items, value === true)"
            />
            <span class="flex min-w-0 flex-1 items-center gap-1.5 font-medium text-highlighted">
              <span class="size-3 shrink-0 rounded-full" :class="group.category ? 'bg-(--category-500)' : 'bg-accented'" :style="taskCategoryStyle(group.category)" />
              <span class="truncate">{{ group.category?.name ?? $t('maintenance.taskCategories.without') }}</span>
            </span>
            <span class="text-xs text-muted">{{ $t('maintenance.import.groupCount', { chosen: groupAvailable(group.items).filter(template => chosen.has(template.id)).length, total: groupAvailable(group.items).length }) }}</span>
          </label>
          <ul class="divide-y divide-default" :class="{ 'border-t border-default': showGroups }">
            <li v-for="template in group.items" :key="template.id" :data-template="template.id">
              <label
                class="flex items-start gap-3 p-3"
                :class="isExisting(template) ? 'cursor-not-allowed opacity-60' : 'cursor-pointer hover:bg-elevated/50'"
              >
                <UCheckbox
                  :model-value="isExisting(template) || chosen.has(template.id)" :disabled="isExisting(template)" class="mt-0.5"
                  :aria-label="template.title" @update:model-value="(value: boolean | 'indeterminate') => toggle(template.id, value === true)"
                />
                <span class="min-w-0 flex-1 space-y-1">
                  <span class="flex flex-wrap items-center gap-2">
                    <span class="font-medium text-highlighted">{{ template.title }}</span>
                    <UBadge v-if="template.level" :color="levelColor(template.level)" variant="outline" size="sm">{{ levelLabel(template.level) }}</UBadge>
                  </span>
                  <span v-if="template.description" class="line-clamp-2 block text-sm text-muted">{{ template.description }}</span>
                  <span class="flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted">
                    <span v-if="template.durationMinutes" class="inline-flex items-center gap-1"><UIcon name="i-lucide-clock" class="size-3.5" />{{ formatDuration(template.durationMinutes) }}</span>
                    <span v-if="template.checklist.length" class="inline-flex items-center gap-1"><UIcon name="i-lucide-list-checks" class="size-3.5" />{{ $t('maintenance.import.steps', template.checklist.length) }}</span>
                    <span v-if="isExisting(template)" class="inline-flex items-center gap-1 font-medium text-success"><UIcon name="i-lucide-check" class="size-3.5" />{{ $t('maintenance.import.existing') }}</span>
                  </span>
                  <span v-if="template.prerequisites.length" class="flex items-start gap-1 text-xs text-muted" data-template-prerequisites>
                    <UIcon name="i-lucide-list-ordered" class="size-3.5 shrink-0" />{{ $t('maintenance.templates.after', { templates: template.prerequisites.map(other => other.title).join(', ') }) }}
                  </span>
                </span>
              </label>
            </li>
          </ul>
        </section>
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          icon="i-lucide-copy-plus" :label="$t('maintenance.import.create', chosen.size)" :loading="saving" :disabled="!chosen.size"
          data-import-submit @click="save"
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Aircraft, TaskTemplate } from '~/types/maintenance'

/** Lets administrators choose which templates become tasks on a board: of a workshop visit or, with eventId, of an activity. */
const props = defineProps<{
  aircraft?: Aircraft
  eventId?: string
  /** The visit whose board gets the tasks, null for the board without period. */
  workshopId?: string | null
  boardLabel: string
  /** Templates that already have a task on that board. */
  existing: string[]
}>()
const emit = defineEmits<{ imported: [created: number] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { levelLabel, levelColor, formatDuration } = useMaintenance()

const templates = ref<TaskTemplate[]>([])
const chosen = ref(new Set<string>())
const loading = ref(false)
const saving = ref(false)

const applies = (template: TaskTemplate) => !props.aircraft || templateApplies(template, props.aircraft)
const isExisting = (template: TaskTemplate) => props.existing.includes(template.id)
const { categories, load: loadCategories } = useTaskCategories(props.eventId ? 'events' : 'maintenance')
const groups = computed(() => groupByTaskCategory(templates.value, categories.value))
// without any category there is nothing to group
const showGroups = computed(() => groups.value.some(group => group.category))
const groupAvailable = (items: TaskTemplate[]) => items.filter(template => !isExisting(template))
const groupState = (items: TaskTemplate[]) => {
  const open = groupAvailable(items)
  const count = open.filter(template => chosen.value.has(template.id)).length
  return count === 0 ? false : count === open.length ? true : 'indeterminate'
}
const toggleGroup = (items: TaskTemplate[], value: boolean) => {
  const next = new Set(chosen.value)
  groupAvailable(items).forEach(template => value ? next.add(template.id) : next.delete(template.id))
  chosen.value = next
}
const available = computed(() => templates.value.filter(template => !isExisting(template)))
const allChosen = computed(() => available.value.length > 0 && available.value.every(template => chosen.value.has(template.id)))

const toggle = (id: string, value: boolean) => {
  const next = new Set(chosen.value)
  if (value) {
    next.add(id)
  } else {
    next.delete(id)
  }
  chosen.value = next
}
const toggleAll = () => {
  chosen.value = allChosen.value ? new Set() : new Set(available.value.map(template => template.id))
}

// Nothing is preselected: not every visit does all the work.
watch(open, async (isOpen) => {
  if (!isOpen) {
    return
  }
  chosen.value = new Set()
  loading.value = true
  const [{ data, error }] = await Promise.all([useAPI<TaskTemplate[]>(props.eventId ? `/events/${props.eventId}/task-templates` : '/maintenance/templates', { method: 'GET' }), loadCategories()])
  loading.value = false
  if (error.value) {
    toast.add({ title: t('maintenance.loadError'), icon: 'i-lucide-bomb', color: 'error' })
  }
  templates.value = (data.value ?? []).filter(applies)
}, { immediate: true })

const save = async () => {
  if (!chosen.value.size) {
    return
  }
  saving.value = true
  const templateIds = [...chosen.value]
  const body = props.eventId ? { templateIds } : { workshopId: props.workshopId, templateIds }
  const { data, error } = await useAPI<{ created: number }>(`${props.eventId ? `/events/${props.eventId}` : `/maintenance/aircraft/${props.aircraft!.id}`}/import-templates`, { method: 'POST', body })
  saving.value = false
  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('imported', (data.value as { created: number }).created)
}
</script>
