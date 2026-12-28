<template>
  <div class="grid items-start gap-4 lg:grid-cols-3">
    <section
      v-for="status in TASK_STATUSES" :key="status" :aria-label="statusLabel(status)"
      class="rounded-xl bg-elevated/60 p-3 outline-2 outline-offset-2 transition-colors"
      :class="dropTarget === status ? 'bg-primary/10 outline-primary outline-dashed' : 'outline-transparent'"
      @dragover="onDragOver($event, status)" @dragleave="onDragLeave($event, status)" @drop.prevent="onDrop(status)"
    >
      <header class="mb-3 flex h-9 items-center gap-2 px-1">
        <span class="size-2.5 rounded-full" :class="dotClass[status]" />
        <h2 class="font-semibold text-highlighted">{{ statusLabel(status) }}</h2>
        <UBadge color="neutral" variant="subtle" size="sm">{{ column(status).length }}</UBadge>
        <UButton
          v-if="status === 'OPEN' && canAdd" class="ml-auto" size="sm" color="neutral" variant="outline" icon="i-lucide-plus"
          :aria-label="$t('maintenance.task.add')" @click="emit('add')"
        />
      </header>
      <ul class="space-y-2.5">
        <li
          v-for="task in column(status)" :key="task.id" :data-task="task.id"
          :draggable="!task.signedAt" :class="{ 'opacity-40': draggedId === task.id }"
          @dragstart="onDragStart($event, task)" @dragend="onDragEnd"
        >
          <!-- a div instead of a button: Firefox does not start a drag on buttons -->
          <div
            role="button" tabindex="0"
            class="flex min-h-26 w-full flex-col gap-2 rounded-lg border p-3.5 text-left transition-colors focus-visible:outline-2 focus-visible:outline-primary"
            :class="[task.signedAt ? 'cursor-pointer' : 'cursor-grab active:cursor-grabbing', task.taskCategory ? CATEGORY_CARD : 'border-default bg-default hover:border-primary']"
            :style="taskCategoryStyle(task.taskCategory)" :data-card-color="task.taskCategory?.color"
            :title="task.signedAt ? $t('maintenance.board.locked') : $t('maintenance.board.dragHint')"
            @click="emit('open', task.id)" @keydown.enter.prevent="emit('open', task.id)" @keydown.space.prevent="emit('open', task.id)"
          >
            <span class="flex items-start justify-between gap-2">
              <span class="font-medium text-highlighted [overflow-wrap:anywhere] hyphens-auto">{{ task.title }}</span>
              <UIcon v-if="task.status === 'DONE'" name="i-lucide-check" class="size-5 shrink-0 text-success" />
              <UBadge v-else-if="task.level" :color="levelColor(task.level)" variant="outline" size="sm" class="shrink-0">{{ levelLabel(task.level) }}</UBadge>
            </span>
            <span v-if="task.description" class="line-clamp-2 text-sm text-muted">{{ task.description }}</span>
            <span v-if="task.taskCategory" class="flex">
              <MaintenanceTaskCategoryBadge :category="task.taskCategory" data-card-category />
            </span>
            <span v-if="task.defect" class="flex min-w-0 items-center gap-1.5 rounded-md bg-primary/10 px-2 py-1 text-xs text-primary">
              <UIcon name="i-lucide-triangle-alert" class="size-3.5 shrink-0" />
              <span class="truncate">{{ task.defect.title }}</span>
            </span>
            <span v-if="isTaskBlocked(task) && !task.signedAt" class="flex min-w-0 items-start gap-1.5 text-xs font-medium text-warning" data-card-blocked>
              <UIcon name="i-lucide-lock" class="size-3.5 shrink-0" />
              <span class="line-clamp-2 [overflow-wrap:anywhere]">{{ $t('maintenance.board.waitsFor', { tasks: openTitles(task) }) }}</span>
            </span>
            <span class="flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted">
              <span v-if="task.status === 'OPEN' && task.durationMinutes" class="inline-flex items-center gap-1"><UIcon name="i-lucide-clock" class="size-3.5" />{{ formatDuration(task.durationMinutes) }}</span>
              <span v-if="task.status === 'IN_PROGRESS' && task.checklistTotal" class="inline-flex items-center gap-1"><UIcon name="i-lucide-list-checks" class="size-3.5" />{{ task.checklistDone }}/{{ task.checklistTotal }}</span>
              <span v-if="task.deadline && task.status !== 'DONE'" class="inline-flex items-center gap-1 font-medium text-warning"><UIcon name="i-lucide-calendar" class="size-3.5" />{{ $t('maintenance.board.deadline', { date: formatDay(task.deadline) }) }}</span>
              <span v-if="task.noteCount" class="inline-flex items-center gap-1" :title="$t('maintenance.board.notes', task.noteCount)"><UIcon name="i-lucide-message-square" class="size-3.5" />{{ task.noteCount }}</span>
            </span>
            <span v-if="task.assignees?.length" class="flex min-w-0 items-start gap-1.5 text-xs text-default" data-card-assignees>
              <UIcon name="i-lucide-user" class="size-3.5 shrink-0 text-muted" />
              <span class="line-clamp-2 [overflow-wrap:anywhere]">{{ task.assignees.map(person => person.name ?? $t('common.unknownUser')).join(' · ') }}</span>
            </span>
            <span v-if="task.status === 'DONE'" class="space-y-0.5 text-xs">
              <span v-if="task.doneBy" class="block text-muted">{{ $t('maintenance.task.doneBy', { name: task.doneBy.name ?? $t('common.unknownUser'), date: formatWhen(task.doneAt) }) }}</span>
              <span v-if="task.signedAt" class="flex items-center gap-1 text-success"><UIcon name="i-lucide-shield-check" class="size-3.5" />{{ $t('maintenance.task.signedBy', { name: task.signedBy?.name ?? $t('common.unknownUser'), date: formatWhen(task.signedAt) }) }}</span>
              <span v-else-if="task.level" class="flex items-center gap-1 font-medium text-warning"><UIcon name="i-lucide-clock" class="size-3.5" />{{ $t('maintenance.board.notSigned') }}</span>
            </span>
          </div>
        </li>
        <li v-if="!column(status).length" class="px-1 py-2 text-sm text-muted">{{ $t('maintenance.board.noTasks') }}</li>
      </ul>
    </section>
  </div>
</template>

<script lang="ts" setup>
import type { TaskDetail, TaskStatus, TaskSummary } from '~/types/maintenance'

/**
 * The columns of a board with their cards, moved by drag and drop: the maintenance (`/maintenance`) and the activities
 * (`/events/<id>`). The page loads and filters the tasks and opens them.
 */
const props = defineProps<{ tasks: TaskSummary[], api: string, canAdd?: boolean }>()
/** moved: also after a refused move, somebody else changed the board */
const emit = defineEmits<{ open: [id: string], add: [], moved: [] }>()

// a card of a category: its lightest shade as background, a strip of the full colour on the left
const CATEGORY_CARD = 'border-(--category-200) border-l-4 border-l-(--category-500) bg-(--category-50) hover:border-(--category-400) hover:border-l-(--category-500)'

const { t } = useI18n()
const toast = useToast()
const { levelLabel, statusLabel, levelColor, formatDuration, formatDay, formatWhen } = useMaintenance()

const dotClass: Record<TaskStatus, string> = { OPEN: 'bg-(--ui-text-dimmed)', IN_PROGRESS: 'bg-warning', DONE: 'bg-success' }
const column = (status: TaskStatus) => props.tasks.filter(task => task.status === status)

// --- drag and drop between the columns

const draggedId = ref<string | null>(null)
const dropTarget = ref<TaskStatus | null>(null)
const draggedTask = () => props.tasks.find(task => task.id === draggedId.value)

const onDragStart = (event: DragEvent, task: TaskSummary) => {
  draggedId.value = task.id
  if (event.dataTransfer) {
    event.dataTransfer.effectAllowed = 'move'
    event.dataTransfer.setData('text/plain', task.id)
  }
}
const onDragEnd = () => {
  draggedId.value = null
  dropTarget.value = null
}
const onDragOver = (event: DragEvent, status: TaskStatus) => {
  const task = draggedTask()
  if (!task || task.status === status) {
    return
  }
  event.preventDefault()
  if (event.dataTransfer) {
    event.dataTransfer.dropEffect = 'move'
  }
  dropTarget.value = status
}
const onDragLeave = (event: DragEvent, status: TaskStatus) => {
  // dragleave also fires when moving onto a child of the column
  if (dropTarget.value === status && !(event.currentTarget as HTMLElement).contains(event.relatedTarget as Node | null)) {
    dropTarget.value = null
  }
}
const onDrop = async (status: TaskStatus) => {
  const task = draggedTask()
  onDragEnd()
  if (task && task.status !== status) {
    await moveTask(task, status)
  }
}

const openTitles = (task: TaskSummary) => openPrerequisites(task).map(other => other.title).join(', ')

const moveTask = async (task: TaskSummary, status: TaskStatus) => {
  // a task that waits for others only goes back
  if (isTaskBlocked(task) && TASK_STATUSES.indexOf(status) > TASK_STATUSES.indexOf(task.status)) {
    toast.add({ title: t('maintenance.board.blocked', { tasks: openTitles(task) }), icon: 'i-lucide-lock', color: 'warning' })
    return
  }
  const previous = task.status
  task.status = status // move the card right away, the answer fills in done/checklist details
  const { data, error } = await useAPI<TaskDetail>(`${props.api}/tasks/${task.id}/status`, { method: 'PUT', body: { status } })
  if (error.value || !data.value) {
    task.status = previous
    toast.add({ title: t('maintenance.board.moveError'), icon: 'i-lucide-bomb', color: 'error' })
    // changed by somebody else meanwhile, e.g. a task that has to be done first was reopened
    if (error.value?.statusCode === 409) {
      emit('moved')
    }
    return
  }
  emit('moved')
}
</script>
