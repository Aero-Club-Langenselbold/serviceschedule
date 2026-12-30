<template>
  <UModal v-model:open="open" :title="template ? $t('maintenance.templates.edit') : $t('maintenance.templates.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton :topic="eventTypes ? 'events/templates#create' : 'maintenance/templates#create'" dialog />
    </template>
    <template #body>
      <form id="template-form" class="space-y-5" @submit.prevent="save">
        <UFormField :label="$t('maintenance.task.title')" required>
          <UInput v-model="form.title" :placeholder="$t('maintenance.task.titlePlaceholder')" class="w-full" autofocus />
        </UFormField>
        <UFormField v-if="!eventTypes" :label="$t('maintenance.level.name')">
          <URadioGroup v-model="form.level" orientation="horizontal" variant="table" :items="levelItems" />
        </UFormField>
        <UFormField v-if="taskCategories.length" :label="$t('maintenance.taskCategories.field')" :help="$t('maintenance.taskCategories.templateHint')" class="sm:w-1/2 sm:pr-2">
          <USelect v-model="taskCategoryId" :items="taskCategoryItems" class="w-full" data-testid="template-task-category" />
        </UFormField>
        <UFormField v-if="eventTypes?.length" :label="$t('events.templates.types')" :help="$t('events.templates.typesHint')">
          <USelectMenu
            v-model="typeIds" :items="eventTypes.map(type => ({ label: type.name, value: type.id }))" value-key="value" multiple class="w-full"
            :placeholder="$t('events.templates.allTypes')" data-testid="template-event-types"
          />
        </UFormField>
        <div v-if="!eventTypes" class="grid gap-4 sm:grid-cols-2">
          <UFormField :label="$t('maintenance.templates.category')" required>
            <USelect v-model="category" :items="categoryItems" class="w-full" data-testid="template-category" />
          </UFormField>
          <UFormField :label="$t('maintenance.templates.aircraftTypes')" :hint="form.aircraftTypes.length ? undefined : $t('maintenance.templates.allTypes')">
            <USelectMenu v-model="form.aircraftTypes" :items="typeItems" multiple create-item class="w-full" :placeholder="$t('maintenance.templates.allTypes')" @create="addType" />
          </UFormField>
        </div>
        <p v-if="!eventTypes" class="-mt-3 text-xs text-muted">{{ $t('maintenance.templates.aircraftTypesHint') }}</p>
        <UFormField :label="$t('maintenance.duration.name')" class="sm:w-1/2 sm:pr-2">
          <USelect v-model="duration" :items="durationItems" class="w-full" />
        </UFormField>
        <UFormField :label="$t('maintenance.task.description')">
          <UTextarea v-model="description" :rows="2" autoresize class="w-full" :placeholder="$t('maintenance.task.descriptionPlaceholder')" />
        </UFormField>
        <UFormField :label="$t('maintenance.documents.title')" :help="$t('maintenance.templates.documentHint')">
          <MaintenanceDocumentLinks v-model="documents" />
        </UFormField>
        <UFormField :label="$t('maintenance.task.checklist')" :help="$t('maintenance.task.checklistHint')">
          <UTextarea v-model="checklist" :rows="3" autoresize class="w-full" />
        </UFormField>
        <UFormField v-if="prerequisiteItems.length" :label="$t('maintenance.task.prerequisites')" :help="$t('maintenance.templates.prerequisitesHint')">
          <USelectMenu
            v-model="form.prerequisiteIds" :items="prerequisiteItems" value-key="value" multiple class="w-full"
            :placeholder="$t('maintenance.task.noPrerequisites')" :search-input="{ placeholder: $t('maintenance.templates.search') }"
            icon="i-lucide-list-ordered" data-testid="template-prerequisites"
          />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="template-form" :label="$t('common.save')" :loading="saving" :disabled="!form.title.trim() || documentsInvalid" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AircraftTypeOption, EquipmentCategory, TaskTemplate, TaskTemplateInput } from '~/types/maintenance'
import type { EventTypeRef } from '~/types/event'
import type { DocumentDraft } from '~/composables/useMaintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

/** A template of the maintenance or, with eventTypes (the ones of the club), of the activities: then for types of activities instead of equipment, without level. */
const props = defineProps<{
  template?: TaskTemplate | null
  taskCategoryId?: string | null
  aircraftTypes?: AircraftTypeOption[]
  eventTypes?: EventTypeRef[]
  /** Every template: the ones that may come first are chosen from them. */
  templates: TaskTemplate[]
}>()
const emit = defineEmits<{ saved: [template: TaskTemplate] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { durationItems, levelItems, categoryItems } = useMaintenance()
const { categories: taskCategories, items: taskCategoryItems } = useTaskCategories(props.eventTypes ? 'events' : 'maintenance')

const empty = (): TaskTemplateInput => ({ title: '', description: null, documents: [], level: 'BEGINNER', durationMinutes: null, category: 'AIRCRAFT', aircraftTypes: [], checklist: [], taskCategoryId: null, prerequisiteIds: [] })
const form = ref<TaskTemplateInput>(empty())
const description = ref('')
const documents = ref<DocumentDraft[]>([])
const documentsInvalid = computed(() => documents.value.some(isDocumentInvalid))
const checklist = ref('')
const createdTypes = ref<string[]>([])
const typeIds = ref<string[]>([])
const saving = ref(false)
const taskCategoryId = computed({
  get: () => form.value.taskCategoryId ?? NO_SELECTION,
  set: (id: string) => { form.value.taskCategoryId = id === NO_SELECTION ? null : id }
})
const duration = computed({
  get: () => toDuration(form.value.durationMinutes),
  set: (minutes: number) => { form.value.durationMinutes = fromDuration(minutes) }
})

// types and prerequisites belong to the category, so choosing another one starts without them
const category = computed({
  get: () => form.value.category,
  set: (value: EquipmentCategory) => {
    if (value !== form.value.category) {
      form.value.category = value
      form.value.aircraftTypes = []
      form.value.prerequisiteIds = []
      createdTypes.value = []
    }
  }
})

// templates of the same kind of equipment (only those meet on a board), not the ones that wait for this one themselves
const prerequisiteItems = computed(() => {
  const waiting = props.template ? tasksWaitingFor(props.template.id, props.templates) : new Set<string>()
  return props.templates
    .filter(other => form.value.prerequisiteIds.includes(other.id) || ((props.eventTypes || other.category === form.value.category) && !waiting.has(other.id)))
    .map(other => ({ label: titleWithTaskCategory(other), value: other.id }))
    .sort((one, other) => one.label.localeCompare(other.label))
})

const typeItems = computed(() => [...new Set([
  ...(props.aircraftTypes ?? []).filter(option => option.category === form.value.category).map(option => option.type),
  ...createdTypes.value, ...form.value.aircraftTypes
])].sort())

watch(open, (isOpen) => {
  if (isOpen) {
    if (props.template) {
      const { id: _id, taskCategory, prerequisites, types: _types, ...template } = props.template
      form.value = { ...template, aircraftTypes: [...(template.aircraftTypes ?? [])], taskCategoryId: taskCategory?.id ?? null, prerequisiteIds: prerequisites.map(other => other.id) }
    } else {
      form.value = { ...empty(), taskCategoryId: props.taskCategoryId ?? null }
    }
    description.value = props.template?.description ?? ''
    documents.value = toDocumentDrafts(props.template?.documents)
    checklist.value = (props.template?.checklist ?? []).join('\n')
    createdTypes.value = []
    typeIds.value = (props.template?.types ?? []).map(type => type.id)
  }
}, { immediate: true })

const addType = (type: string) => {
  const trimmed = type.trim()
  if (trimmed && !form.value.aircraftTypes.includes(trimmed)) {
    createdTypes.value.push(trimmed)
    form.value.aircraftTypes.push(trimmed)
  }
}

const save = async () => {
  if (!form.value.title.trim() || documentsInvalid.value) {
    return
  }
  saving.value = true
  const fields = { ...form.value, description: description.value, documents: documentsToSave(documents.value), checklist: splitLines(checklist.value) }
  const { level: _level, category: _category, aircraftTypes: _aircraftTypes, ...ofEvents } = fields
  const body = props.eventTypes ? { ...ofEvents, typeIds: typeIds.value } : fields
  const path = props.eventTypes ? '/events/task-templates' : '/maintenance/templates'
  const { data, error } = props.template
    ? await useAPI<TaskTemplate>(`${path}/${props.template.id}`, { method: 'PUT', body })
    : await useAPI<TaskTemplate>(path, { method: 'POST', body })
  saving.value = false

  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('saved', data.value as TaskTemplate)
}
</script>
