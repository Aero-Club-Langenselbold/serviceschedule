<template>
  <AppPage
    :title="aircraft ? `${aircraft.registration} · ${aircraft.type}` : $t('maintenance.title')"
    :description="period"
    back="/maintenance"
    :back-label="$t('nav.maintenance.overview')"
    :error-message="errorMessage"
    width="full"
  >
    <template v-if="aircraft" #actions>
      <!-- defects belong to the aircraft, not to a visit: they are kept in the defect book -->
      <UButton v-if="uses('DEFECTS')" color="neutral" variant="outline" icon="i-lucide-triangle-alert" :to="`/maintenance/defects?aircraft=${aircraftId}`" data-defect-book>
        {{ $t('maintenance.defects.open') }}
        <UBadge v-if="openDefects" color="warning" variant="subtle" size="sm">{{ openDefects }}</UBadge>
      </UButton>
      <UButton
        color="neutral" variant="outline" icon="i-lucide-notebook-pen" :label="$t('maintenance.logbook.open')"
        :to="`/maintenance/logbook?aircraft=${aircraftId}`" data-logbook-link
      />
      <UButton v-if="canManageMaintenance" color="neutral" variant="outline" icon="i-lucide-copy-plus" :label="$t('maintenance.board.importTemplates')" @click="importOpen = true" />
      <template v-if="canManageAircraft">
        <UButton color="neutral" variant="outline" icon="i-lucide-pencil" :aria-label="$t('maintenance.aircraft.edit')" data-edit-aircraft @click="aircraftFormOpen = true" />
        <ConfirmationDialog
          variant="outline" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
          :tooltip="$t('maintenance.aircraft.delete')" :modal-title="$t('maintenance.aircraft.deleteConfirm')"
          :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="deleteAircraft"
        />
      </template>
    </template>

    <!-- Kanban board -->
    <div class="mb-4 flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
      <!-- every workshop visit has its own board -->
      <div class="flex items-center gap-2">
        <span id="visit-label" class="shrink-0 text-sm text-muted">{{ $t('maintenance.board.visit') }}</span>
        <USelect v-model="visit" :items="visitItems" aria-labelledby="visit-label" class="w-full sm:w-80" data-visit-select />
      </div>
      <!-- only with categories: the club may not use any -->
      <div v-if="taskCategories.length" class="flex items-center gap-2">
        <span id="category-label" class="shrink-0 text-sm text-muted">{{ $t('maintenance.taskCategories.field') }}</span>
        <USelect v-model="categoryFilter" :items="categoryFilterItems" aria-labelledby="category-label" class="w-full sm:w-56" data-category-filter />
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <span class="mr-1 text-sm text-muted">{{ $t('maintenance.level.name') }}</span>
        <UButton
          v-for="option in levelFilters" :key="option.value" size="sm" :label="option.label"
          color="neutral" :variant="level === option.value ? 'solid' : 'outline'"
          :aria-pressed="level === option.value" @click="level = option.value"
        />
      </div>
    </div>

    <BoardKanban :tasks="shownTasks" api="/maintenance" :can-add="canManageMaintenance" @open="openTask" @add="openTaskForm(null)" @moved="refresh" />

    <MaintenanceTaskDetail v-model:open="detailOpen" :task-id="openTaskId" @changed="refresh" @deleted="refresh" @edit="editTask" @duplicated="onTaskDuplicated" />
    <MaintenanceTaskForm
      v-model:open="taskFormOpen" :aircraft-id="aircraftId" :aircraft-label="aircraft ? `${aircraft.registration} · ${aircraft.type}` : undefined"
      :task="editedTask" :defect="defectForTask" :defects="defects" :workshops="visits" :workshop-id="selectedVisit?.id ?? null" @saved="onTaskSaved"
    />
    <MaintenanceTemplateImport
      v-if="aircraft" v-model:open="importOpen" :aircraft="aircraft" :workshop-id="selectedVisit?.id ?? null" :board-label="boardLabel"
      :existing="existingTemplateIds" @imported="onImported"
    />
    <MaintenanceAircraftForm v-model:open="aircraftFormOpen" :aircraft="aircraft" @saved="refresh" @changed="refresh" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Aircraft, Defect, SkillLevel, TaskDetail, TaskSummary, WorkshopSlot } from '~/types/maintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

definePageMeta({
  help: 'maintenance/board',
  modules: ['MAINTENANCE'],
  middleware: ['authenticated']
})

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const toast = useToast()
const { canManageMaintenance, canManageAircraft } = storeToRefs(useUserStore())
const { uses } = useClubsStore()
const { levelLabel, isDefectOpen, formatPeriod } = useMaintenance()

const aircraftId = computed(() => String(route.params.id))
const aircraft = ref<Aircraft | null>(null)
const tasks = ref<TaskSummary[]>([])
const visits = ref<WorkshopSlot[]>([])
const defects = ref<Defect[]>([])
const errorMessage = ref<string | null>(null)

// Open defects of the aircraft: the link to the defect book shows how many, the task form links tasks to them.
const openDefects = computed(() => defects.value.filter(isDefectOpen).length)

// --- workshop visits: every visit has its own board, tasks outside the workshop are on the board without period

// Without a choice in the URL: the visit running today or else the next one, else the board without period.
// Finished visits only open when chosen explicitly.
const defaultVisit = computed(() => aircraft.value?.workshop?.id ?? NO_SELECTION)
const visit = computed({
  get: () => {
    const chosen = route.query.visit
    return typeof chosen === 'string' && (chosen === NO_SELECTION || visits.value.some(slot => slot.id === chosen)) ? chosen : defaultVisit.value
  },
  set: (value: string) => router.replace({ query: { ...route.query, visit: value } })
})
const selectedVisit = computed(() => visits.value.find(slot => slot.id === visit.value) ?? null)
const visitLabel = (slot: WorkshopSlot) => [formatPeriod(slot.startDate, slot.endDate), slot.note].filter(Boolean).join(' · ')
const boardLabel = computed(() => selectedVisit.value ? visitLabel(selectedVisit.value) : t('maintenance.board.unscheduled'))
const todayIso = () => {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}
// running and upcoming visits first (in date order), finished ones below their own heading, latest first
const visitItems = computed(() => {
  const today = todayIso()
  const toItem = (slot: WorkshopSlot) => ({ label: visitLabel(slot), value: slot.id })
  const upcoming = visits.value.filter(slot => slot.endDate >= today).map(toItem)
  const past = visits.value.filter(slot => slot.endDate < today).reverse().map(toItem)
  return [
    ...upcoming,
    { label: t('maintenance.board.unscheduled'), value: NO_SELECTION },
    ...(past.length ? [{ type: 'separator' as const }, { type: 'label' as const, label: t('maintenance.visits.past') }, ...past] : [])
  ]
})

const period = computed(() => {
  if (!aircraft.value) {
    return undefined
  }
  return selectedVisit.value
    ? `${t('maintenance.workshopPeriod')}: ${visitLabel(selectedVisit.value)}`
    : t('maintenance.board.unscheduledDescription')
})

const level = ref<SkillLevel | 'ALL'>('ALL')
const levelFilters = computed(() => [
  { label: t('maintenance.level.all'), value: 'ALL' as const },
  ...SKILL_LEVELS.map(value => ({ label: levelLabel(value), value }))
])
const shownTasks = computed(() => tasks.value.filter(task => (level.value === 'ALL' || task.level === level.value) && matchesCategory(task)))

// --- categories of the tasks: filter in the URL (?category=<id>|none), all without it
const { categories: taskCategories, load: loadCategories } = useTaskCategories()
const { categoryFilter, categoryFilterItems, matchesCategory } = useTaskCategoryFilter(taskCategories)

const existingTemplateIds = computed(() => tasks.value.map(task => task.templateId).filter((id): id is string => !!id))

// The latest request wins, so switching visits quickly never shows the board of the previous one.
let taskRequest = 0
const fetchTasks = async () => {
  const request = ++taskRequest
  const workshopId = selectedVisit.value?.id
  const { data, error } = await useAPI<TaskSummary[]>(`/maintenance/aircraft/${aircraftId.value}/tasks`, { method: 'GET', query: workshopId ? { workshopId } : {} })
  if (request !== taskRequest) {
    return
  }
  if (error.value) {
    errorMessage.value = t('maintenance.loadError')
  }
  tasks.value = data.value ?? []
}

const fetchData = async () => {
  const id = aircraftId.value
  const boardBefore = visit.value
  const [aircraftResult, visitResult, defectResult] = await Promise.all([
    useAPI<Aircraft>(`/maintenance/aircraft/${id}`, { method: 'GET' }),
    useAPI<WorkshopSlot[]>('/maintenance/workshop', { method: 'GET', query: { aircraftId: id } }),
    uses('DEFECTS') ? useAPI<Defect[]>(`/maintenance/aircraft/${id}/defects`, { method: 'GET' }) : null,
    loadCategories()
  ])
  if (aircraftResult.error.value?.statusCode === 404) {
    return navigateTo('/maintenance')
  }
  errorMessage.value = aircraftResult.error.value || visitResult.error.value || defectResult?.error.value ? t('maintenance.loadError') : null
  aircraft.value = aircraftResult.data.value ?? aircraft.value
  visits.value = (visitResult.data.value ?? []).filter(slot => slot.aircraftId === id)
  defects.value = defectResult?.data.value ?? []
  // when the shown board changed (e.g. the default visit is known now), the watcher below loads it
  if (visit.value === boardBefore) {
    await fetchTasks()
  }
}
const refresh = () => fetchData()
watch(visit, fetchTasks)

// --- task dialogs

const openTaskId = computed(() => (typeof route.query.task === 'string' ? route.query.task : null))
const detailOpen = computed({
  get: () => !!openTaskId.value,
  set: (isOpen: boolean) => {
    if (!isOpen) {
      router.replace({ query: { ...route.query, task: undefined } })
    }
  }
})
const openTask = (id: string) => router.replace({ query: { ...route.query, task: id } })

const taskFormOpen = ref(false)
const editedTask = ref<TaskDetail | null>(null)
const defectForTask = ref<Defect | null>(null)
const openTaskForm = (task: TaskDetail | null, defect: Defect | null = null) => {
  editedTask.value = task
  defectForTask.value = defect
  taskFormOpen.value = true
}
const editTask = (task: TaskDetail) => {
  detailOpen.value = false
  openTaskForm(task)
}
// The copy is on the board of the original: close the original, show the copy on the board and edit it right away.
const onTaskDuplicated = async (task: TaskDetail) => {
  editTask(task)
  await fetchData()
}
// The board switches to the visit of the saved task, so it shows up where it was put.
const onTaskSaved = async (task: TaskDetail) => {
  toast.add({ title: t('maintenance.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  await router.replace({ query: { ...route.query, visit: task.workshopId ?? NO_SELECTION, task: task.id } })
  await fetchData()
}

const importOpen = ref(false)
const onImported = async (created: number) => {
  toast.add({ title: t('maintenance.board.imported', created), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
}

// --- task from a defect: the defect book links here with ?newTaskFor=<defectId>

const openTaskFormForDefect = async () => {
  const defectId = route.query.newTaskFor
  if (typeof defectId !== 'string') {
    return
  }
  await router.replace({ query: { ...route.query, newTaskFor: undefined } })
  const defect = defects.value.find(item => item.id === defectId)
  if (defect && canManageMaintenance.value) {
    openTaskForm(null, defect)
  }
}

// --- aircraft

const aircraftFormOpen = ref(false)
const deleteAircraft = async () => {
  const { error } = await useAPI(`/maintenance/aircraft/${aircraftId.value}`, { method: 'DELETE' })
  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('maintenance.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  await navigateTo('/maintenance')
}

onMounted(async () => {
  await fetchData()
  await openTaskFormForDefect()
})
</script>
