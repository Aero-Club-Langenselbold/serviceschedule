<template>
  <UModal v-model:open="open" :title="task ? $t('maintenance.task.edit') : $t('maintenance.task.add')" :description="boardLabel ?? aircraftLabel" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton :topic="eventId ? 'events/board#create' : 'maintenance/board#create'" dialog />
    </template>
    <template #body>
      <form id="task-form" class="space-y-5" @submit.prevent="save">
        <UFormField :label="$t('maintenance.task.title')" required>
          <UInput v-model="form.title" :placeholder="$t('maintenance.task.titlePlaceholder')" class="w-full" autofocus />
        </UFormField>
        <UFormField v-if="workshops?.length" :label="$t('maintenance.board.visit')">
          <USelect v-model="workshopId" :items="workshopItems" class="w-full" />
        </UFormField>
        <UFormField v-if="!eventId" :label="$t('maintenance.level.name')">
          <URadioGroup v-model="form.level" orientation="horizontal" variant="table" :items="levelItems" />
        </UFormField>
        <UFormField v-if="eventId" :label="$t('events.board.assignees')" :help="$t('events.board.assigneesHint')">
          <USelectMenu
            v-model="assigneeIds" :items="assigneeItems" value-key="value" multiple class="w-full" :placeholder="$t('events.board.noAssignees')"
            :search-input="{ placeholder: $t('events.board.searchAssignees') }" icon="i-lucide-user" data-testid="task-assignees"
          />
        </UFormField>
        <UFormField v-if="taskCategories.length" :label="$t('maintenance.taskCategories.field')" class="sm:w-1/2 sm:pr-2">
          <USelect v-model="taskCategoryId" :items="taskCategoryItems" class="w-full" data-testid="task-category" />
        </UFormField>
        <div class="grid gap-4 sm:grid-cols-2">
          <UFormField :label="$t('maintenance.duration.name')">
            <USelect v-model="duration" :items="durationItems" class="w-full" />
          </UFormField>
          <UFormField :label="$t('maintenance.task.deadline')">
            <UInput v-model="deadline" type="date" class="w-full" />
          </UFormField>
        </div>
        <UFormField :label="$t('maintenance.task.description')">
          <UTextarea v-model="description" :rows="2" autoresize class="w-full" :placeholder="$t('maintenance.task.descriptionPlaceholder')" />
        </UFormField>
        <UFormField :label="$t('maintenance.documents.title')">
          <p v-if="task?.templateDocuments.length" class="mb-2 text-sm text-muted" data-template-documents>
            {{ $t('maintenance.task.templateDocuments', { documents: task.templateDocuments.map(link => link.title ?? link.url).join(', ') }) }}
          </p>
          <MaintenanceDocumentLinks v-model="documents" />
        </UFormField>
        <UFormField :label="$t('maintenance.task.checklist')" :help="$t('maintenance.task.checklistHint')">
          <UTextarea v-model="checklist" :rows="3" autoresize class="w-full" />
        </UFormField>
        <UFormField v-if="prerequisiteItems.length" :label="$t('maintenance.task.prerequisites')" :help="$t('maintenance.task.prerequisitesHint')">
          <USelectMenu
            v-model="form.prerequisiteIds" :items="prerequisiteItems" value-key="value" multiple class="w-full"
            :placeholder="$t('maintenance.task.noPrerequisites')" :search-input="{ placeholder: $t('maintenance.task.searchTasks') }"
            icon="i-lucide-list-ordered" data-testid="task-prerequisites"
          />
        </UFormField>
        <UFormField v-if="defectItems.length > 1" :label="$t('maintenance.task.defect')">
          <USelect v-model="defectId" :items="defectItems" class="w-full" />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="task-form" :label="$t('common.save')" :loading="saving" :disabled="!form.title.trim() || documentsInvalid" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Defect, Person, TaskDetail, TaskInput, TaskSummary, WorkshopSlot } from '~/types/maintenance'
import type { DocumentDraft } from '~/composables/useMaintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * Creates a task or (with task) edits one; with defect, prefilled from a defect/finding. With eventId a task of the board of
 * this activity: without level, visit and defect, its organizers can be made responsible.
 */
const props = defineProps<{
  aircraftId?: string
  aircraftLabel?: string
  eventId?: string
  boardLabel?: string
  /** Of the activity. */
  organizers?: Person[]
  task?: TaskDetail | null
  defect?: Defect | null
  defects?: Defect[]
  /** Workshop visits of the aircraft; every visit has its own board. */
  workshops?: WorkshopSlot[]
  /** Visit of a new task: the board it was added on, null for the board without period. */
  workshopId?: string | null
}>()
const emit = defineEmits<{ saved: [task: TaskDetail] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { durationItems, levelItems, formatPeriod } = useMaintenance()
const { categories: taskCategories, items: taskCategoryItems } = useTaskCategories(props.eventId ? 'events' : 'maintenance')
const api = computed(() => props.eventId ? `/events/${props.eventId}` : '/maintenance')
/** Where the tasks of the board are listed and created. */
const boardApi = computed(() => props.eventId ? `${api.value}/tasks` : `/maintenance/aircraft/${props.aircraftId}/tasks`)

const empty = (): TaskInput => ({ title: '', description: null, documents: [], level: 'BEGINNER', durationMinutes: null, deadline: null, defectId: null, workshopId: props.workshopId ?? null, checklist: [], taskCategoryId: null, prerequisiteIds: [] })
const form = ref<TaskInput>(empty())
const description = ref('')
const documents = ref<DocumentDraft[]>([])
const documentsInvalid = computed(() => documents.value.some(isDocumentInvalid))
const checklist = ref('')
const deadline = ref('')
const assigneeIds = ref<string[]>([])
const assigneeItems = computed(() => (props.organizers ?? []).map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id })))
const saving = ref(false)
const defectId = computed({
  get: () => form.value.defectId ?? NO_SELECTION,
  set: (id: string) => { form.value.defectId = id === NO_SELECTION ? null : id }
})
const taskCategoryId = computed({
  get: () => form.value.taskCategoryId ?? NO_SELECTION,
  set: (id: string) => { form.value.taskCategoryId = id === NO_SELECTION ? null : id }
})
const workshopId = computed({
  get: () => form.value.workshopId ?? NO_SELECTION,
  set: (id: string) => { form.value.workshopId = id === NO_SELECTION ? null : id }
})
const workshopItems = computed(() => [
  ...[...(props.workshops ?? [])].reverse().map(slot => ({ label: [formatPeriod(slot.startDate, slot.endDate), slot.note].filter(Boolean).join(' · '), value: slot.id })),
  { label: t('maintenance.board.unscheduled'), value: NO_SELECTION }
])
const duration = computed({
  get: () => toDuration(form.value.durationMinutes),
  set: (minutes: number) => { form.value.durationMinutes = fromDuration(minutes) }
})

watch(open, (isOpen) => {
  if (!isOpen) {
    return
  }
  const task = props.task
  if (task) {
    form.value = { title: task.title, description: task.description, documents: task.documents, level: task.level ?? 'BEGINNER', durationMinutes: task.durationMinutes, deadline: task.deadline, defectId: task.defect?.id ?? null, workshopId: task.workshopId, checklist: [], taskCategoryId: task.taskCategory?.id ?? null, prerequisiteIds: task.prerequisites.map(other => other.id) }
  } else if (props.defect) {
    form.value = { ...empty(), title: props.defect.title, level: 'EXPERIENCED', defectId: props.defect.id }
  } else {
    form.value = empty()
  }
  description.value = task?.description ?? props.defect?.description ?? ''
  documents.value = toDocumentDrafts(task?.documents)
  checklist.value = (task?.checklist ?? []).map(item => item.text).join('\n')
  deadline.value = task?.deadline ?? ''
  assigneeIds.value = (task?.assignees ?? []).map(person => person.id)
}, { immediate: true })

// --- order: the tasks of the chosen board that may come first, not the ones that wait for this task themselves

const boardTasks = ref<TaskSummary[]>([])
let boardRequest = 0
watch([open, () => form.value.workshopId], async ([isOpen, workshopId]) => {
  // the latest request wins, so switching the visit quickly never offers the tasks of the previous one
  const request = ++boardRequest
  if (!isOpen) {
    return
  }
  const { data, error } = await useAPI<TaskSummary[]>(boardApi.value, { method: 'GET', query: workshopId ? { workshopId } : {} })
  if (request !== boardRequest) {
    return
  }
  if (error.value) {
    toast.add({ title: t('maintenance.loadError'), icon: 'i-lucide-bomb', color: 'error' })
  }
  // chosen ones stay in the list when the board changes, else they could not be deselected
  const chosen = boardTasks.value.filter(task => form.value.prerequisiteIds.includes(task.id))
  const loaded = data.value ?? []
  boardTasks.value = [...loaded, ...chosen.filter(task => !loaded.some(other => other.id === task.id))]
}, { immediate: true })

const prerequisiteItems = computed(() => {
  const waiting = props.task ? tasksWaitingFor(props.task.id, boardTasks.value) : new Set<string>()
  const titles = new Map((props.task?.prerequisites ?? []).map(other => [other.id, other.title]))
  boardTasks.value.filter(task => !waiting.has(task.id)).forEach(task => titles.set(task.id, titleWithTaskCategory(task)))
  return [...titles].map(([value, label]) => ({ label, value })).sort((one, other) => one.label.localeCompare(other.label))
})

// Open defects without a task, plus the one this task already resolves.
const defectItems = computed(() => [
  { label: t('maintenance.task.noDefect'), value: NO_SELECTION },
  ...(props.defects ?? [])
    .filter(defect => defect.id === form.value.defectId || ((defect.status === 'OPEN' || defect.status === 'IN_PROGRESS') && !defect.signedAt && !defect.task))
    .map(defect => ({ label: defect.title, value: defect.id }))
])

const save = async () => {
  if (!form.value.title.trim() || documentsInvalid.value) {
    return
  }
  saving.value = true
  const fields = { ...form.value, description: description.value, documents: documentsToSave(documents.value), deadline: deadline.value || null, checklist: splitLines(checklist.value) }
  const { level: _level, defectId: _defect, workshopId: _workshop, ...ofEvent } = fields
  const body = props.eventId ? { ...ofEvent, assigneeIds: assigneeIds.value } : fields
  const { data, error } = props.task
    ? await useAPI<TaskDetail>(`${api.value}/tasks/${props.task.id}`, { method: 'PUT', body })
    : await useAPI<TaskDetail>(boardApi.value, { method: 'POST', body })
  saving.value = false

  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('saved', data.value as TaskDetail)
}
</script>
