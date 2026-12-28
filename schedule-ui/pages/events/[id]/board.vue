<template>
  <AppPage
    :title="event ? $t('events.board.title', { name: event.name }) : $t('events.board.open')" :description="description" :error-message="errorMessage" width="full"
    :back="`/events/${eventId}/manage`" :back-label="$t('events.board.back')"
  >
    <template v-if="event" #actions>
      <UBadge v-if="event.activity?.cancelledAt" color="error" variant="subtle" size="lg">{{ $t('events.activity.cancelled') }}</UBadge>
      <UButton color="neutral" variant="outline" icon="i-lucide-copy-plus" :label="$t('maintenance.board.importTemplates')" data-import-templates @click="importOpen = true" />
      <UButton icon="i-lucide-plus" :label="$t('maintenance.task.add')" data-add-task @click="openTaskForm(null)" />
    </template>

    <template v-if="event">
      <div class="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center">
        <USwitch v-model="mine" :label="$t('events.board.mine')" data-mine />
        <!-- only with categories: the club may not use any -->
        <div v-if="categories.length" class="flex items-center gap-2 sm:ms-auto">
          <span id="category-label" class="shrink-0 text-sm text-muted">{{ $t('maintenance.taskCategories.field') }}</span>
          <USelect v-model="categoryFilter" :items="categoryFilterItems" aria-labelledby="category-label" class="w-full sm:w-56" data-category-filter />
        </div>
      </div>

      <BoardKanban :tasks="shownTasks" :api="`/events/${eventId}`" can-add @open="openTask" @add="openTaskForm(null)" @moved="fetchTasks" />
      <p v-if="delayed" class="mt-4 text-sm text-muted" data-delayed>{{ $t('events.delayed') }}</p>

      <MaintenanceTaskDetail ref="detail" v-model:open="detailOpen" :task-id="openTaskId" :event-id="eventId" @changed="fetchTasks" @deleted="fetchTasks" @edit="editTask" @duplicated="onDuplicated" />
      <MaintenanceTaskForm v-model:open="formOpen" :event-id="eventId" :board-label="event.name" :organizers="event.activity!.organizers" :task="editedTask" @saved="onSaved" />
      <MaintenanceTemplateImport v-model:open="importOpen" :event-id="eventId" :board-label="event.name" :existing="existingTemplateIds" @imported="onImported" />
    </template>
  </AppPage>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'
import type { TaskDetail, TaskSummary } from '~/types/maintenance'

/** The board of an activity, for its organizers and event administrators; followed live. The open task is in the URL (?task=). */
definePageMeta({
  help: 'events/board',
  modules: ['EVENTS'],
  middleware: ['authenticated', 'event-admin']
})

const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const toast = useToast()
const { user } = storeToRefs(useUserStore())
const { formatPeriod } = useEvents()

const eventId = String(route.params.id)
const event = ref<EventDetail | null>(null)
const tasks = ref<TaskSummary[]>([])
const errorMessage = ref<string | null>(null)
const description = computed(() => event.value ? [formatPeriod(event.value), event.value.location].filter(Boolean).join(' · ') : undefined)

const { categories, load: loadCategories } = useTaskCategories('events')
const { categoryFilter, categoryFilterItems, matchesCategory } = useTaskCategoryFilter(categories)
const mine = computed({
  get: () => route.query.mine === '1',
  set: (value: boolean) => { router.replace({ query: { ...route.query, mine: value ? '1' : undefined } }) }
})
const shownTasks = computed(() => tasks.value.filter(task => matchesCategory(task) && (!mine.value || task.assignees?.some(person => person.id === user.value?.id))))
const existingTemplateIds = computed(() => tasks.value.map(task => task.templateId).filter((id): id is string => !!id))

const loadEvent = async () => {
  const { data, error } = await useAPI<EventDetail>(`/events/${eventId}`, { method: 'GET' })
  if (data.value && !data.value.activity) {
    // a meeting has no board
    await navigateTo(`/events/${eventId}/manage`, { replace: true })
    return
  }
  const gone = error.value?.statusCode === 404
  if (gone) event.value = null
  if (error.value && (gone || !event.value)) errorMessage.value = t(gone ? 'events.notFound' : 'events.loadError')
  event.value = data.value ?? event.value
}

// the latest request wins
let taskRequest = 0
const fetchTasks = async () => {
  const request = ++taskRequest
  const { data, error } = await useAPI<TaskSummary[]>(`/events/${eventId}/tasks`, { method: 'GET' })
  if (request !== taskRequest) return
  errorMessage.value = error.value ? t('maintenance.loadError') : null
  tasks.value = data.value ?? tasks.value
}

// --- dialogs

const openTaskId = computed(() => typeof route.query.task === 'string' ? route.query.task : null)
const openTask = (id: string) => router.replace({ query: { ...route.query, task: id } })
const detailOpen = computed({
  get: () => !!openTaskId.value,
  set: (isOpen: boolean) => { if (!isOpen) router.replace({ query: { ...route.query, task: undefined } }) }
})
const detail = ref<{ reload: () => Promise<void> } | null>(null)
const formOpen = ref(false)
const editedTask = ref<TaskDetail | null>(null)
const openTaskForm = (task: TaskDetail | null) => {
  editedTask.value = task
  formOpen.value = true
}
const editTask = (task: TaskDetail) => {
  detailOpen.value = false
  openTaskForm(task)
}
const onDuplicated = async (task: TaskDetail) => {
  editTask(task)
  await fetchTasks()
}
const onSaved = async (task: TaskDetail) => {
  toast.add({ title: t('maintenance.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  await openTask(task.id)
  await fetchTasks()
}
const importOpen = ref(false)
const onImported = async (created: number) => {
  toast.add({ title: t('maintenance.board.imported', created), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchTasks()
}

// --- live

// several changes at once, e.g. importing templates, need one request
let pending: ReturnType<typeof setTimeout> | undefined
let eventToo = false
const refresh = (details: boolean) => {
  eventToo ||= details
  pending ??= setTimeout(() => {
    pending = undefined
    fetchTasks()
    if (detailOpen.value) detail.value?.reload()
    if (eventToo) loadEvent()
    eventToo = false
  }, 300)
}
const { delayed, open } = useLiveChannel(`/events/${eventId}/stream`, { refresh: () => refresh(true), onSignal: name => refresh(name === 'event') })
onBeforeUnmount(() => clearTimeout(pending))

onMounted(async () => {
  await Promise.all([loadEvent(), loadCategories()])
  if (!event.value) return
  await fetchTasks()
  open()
})
</script>
