<template>
  <div class="space-y-6">
    <div class="rounded-xl border border-default bg-default p-4" data-checklist-header>
      <div class="flex flex-wrap items-center gap-2">
        <UBadge
          :color="started ? statusColor(summary.status) : 'neutral'" variant="subtle" :label="started ? statusLabel(summary.status) : $t('operations.today.notStarted')"
          data-checklist-status
        />
        <span class="text-sm text-muted">{{ formatDay(summary.date) }}</span>
      </div>
      <p v-if="!started" class="mt-2 text-sm text-muted" data-not-started>{{ $t('operations.today.startHint') }}</p>
      <dl v-if="started" class="mt-3 space-y-1 text-sm">
        <div class="flex flex-wrap gap-x-1.5" data-created-by>
          <dt class="text-muted">{{ $t('operations.checklist.createdBy') }}:</dt>
          <dd class="font-medium text-highlighted">{{ summary.createdBy?.name ?? $t('operations.checklist.unknownUser') }}</dd>
          <dd class="text-muted">({{ formatWhen(summary.createdAt) }})</dd>
        </div>
        <div v-if="summary.submittedAt" class="flex flex-wrap gap-x-1.5" data-submitted-by>
          <dt class="text-muted">{{ $t('operations.checklist.submittedBy') }}:</dt>
          <dd class="font-medium text-highlighted">{{ summary.submittedBy?.name ?? $t('operations.checklist.unknownUser') }}</dd>
          <dd class="text-muted">({{ formatWhen(summary.submittedAt) }})</dd>
        </div>
        <div v-if="summary.instructor" class="flex flex-wrap gap-x-1.5" data-assigned-instructor>
          <dt class="text-muted">{{ $t('operations.checklist.assignedTo') }}:</dt>
          <dd class="font-medium text-highlighted">{{ summary.instructor.name ?? $t('operations.checklist.unknownUser') }}</dd>
        </div>
        <div v-if="summary.approvedAt" class="flex flex-wrap gap-x-1.5" data-approved-by>
          <dt class="text-muted">{{ $t('operations.checklist.approvedBy') }}:</dt>
          <dd class="font-medium text-highlighted">{{ summary.approvedBy?.name ?? $t('operations.checklist.unknownUser') }}</dd>
          <dd class="text-muted">({{ formatWhen(summary.approvedAt) }})</dd>
        </div>
      </dl>
      <div class="mt-4 space-y-1">
        <div class="flex justify-between text-xs text-muted">
          <span>{{ $t('operations.checklist.progress', { checked: summary.checkedCount, total: summary.itemCount }) }}</span>
          <span v-if="summary.notOkCount" class="font-medium text-error">{{ $t('operations.checklist.notOkCount', summary.notOkCount) }}</span>
        </div>
        <UProgress :model-value="summary.checkedCount" :max="Math.max(summary.itemCount, 1)" size="sm" />
      </div>
    </div>

    <ol class="space-y-3">
      <li
        v-for="item in detail.items" :key="item.id" :data-item="item.position"
        class="rounded-xl border bg-default p-4"
        :class="item.result === 'NOT_OK' ? 'border-error/50' : item.result === 'OK' ? 'border-success/40' : 'border-default'"
      >
        <div class="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
          <p class="min-w-0 font-medium text-highlighted">
            <span class="mr-1 text-muted">{{ item.position + 1 }}.</span>{{ item.text }}
          </p>
          <div class="flex shrink-0 gap-2">
            <UButton
              icon="i-lucide-check" :label="$t('operations.result.OK')" :disabled="!detail.editable || busy || !!item.defect"
              :color="item.result === 'OK' ? 'success' : 'neutral'" :variant="item.result === 'OK' ? 'solid' : 'outline'"
              :aria-pressed="item.result === 'OK'" data-result="OK" @click="toggle(item, 'OK')"
            />
            <UButton
              icon="i-lucide-x" :label="$t('operations.result.NOT_OK')" :disabled="!detail.editable || busy || !!item.defect"
              :color="item.result === 'NOT_OK' ? 'error' : 'neutral'" :variant="item.result === 'NOT_OK' ? 'solid' : 'outline'"
              :aria-pressed="item.result === 'NOT_OK'" data-result="NOT_OK" @click="toggle(item, 'NOT_OK')"
            />
          </div>
        </div>

        <div v-if="detail.editable" class="mt-3">
          <UInput
            v-model="comments[item.id]" :placeholder="$t('operations.checklist.commentPlaceholder')" class="w-full"
            :aria-label="$t('operations.checklist.comment')" data-comment @blur="saveComment(item)" @keydown.enter.prevent="saveComment(item)"
          />
        </div>
        <p v-else-if="item.comment" class="mt-2 text-sm text-default" data-comment-text>{{ item.comment }}</p>

        <div class="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-muted">
          <span v-if="item.checkedBy">{{ $t('operations.checklist.checkedBy', { name: item.checkedBy.name ?? $t('common.unknownUser'), when: formatWhen(item.checkedAt) }) }}</span>
          <ULink
            v-if="item.defect && uses('DEFECTS')" :to="{ path: '/maintenance/defects', query: { defect: item.defect.id } }"
            class="inline-flex items-center gap-1 font-medium text-error" data-defect-link
          >
            <UIcon name="i-lucide-triangle-alert" class="size-3.5" />
            {{ $t('operations.defect.linked', { title: item.defect.title }) }}
          </ULink>
        </div>
      </li>
    </ol>

    <!-- who shall approve: the flight instructor of the day unless another one is chosen -->
    <UFormField
      v-if="started && detail.editable && detail.instructors.length" class="rounded-xl border border-default bg-default p-4"
      :label="$t('operations.checklist.instructor')" :help="$t(detail.dayInstructor || instructor !== NO_SELECTION ? 'operations.checklist.instructorHint' : 'operations.checklist.noInstructorHint')"
    >
      <USelect v-model="instructor" :items="instructorItems" class="w-full sm:w-80" data-checklist-instructor />
    </UFormField>

    <!-- reporting a defect and the actions stay at the bottom of the window while the list scrolls, like saving the availabilities -->
    <div
      v-if="canReport || detail.submittable || detail.approvable || detail.reopenable || detail.editable"
      class="sticky bottom-0 z-10 -mx-4 flex flex-col gap-3 border-t border-default bg-default/95 px-4 py-3 backdrop-blur sm:mx-0 sm:flex-row sm:items-center sm:justify-end sm:rounded-xl sm:border"
      data-checklist-actions
    >
      <UButton
        v-if="canReport" icon="i-lucide-triangle-alert" color="error" variant="soft" class="shrink-0 sm:mr-auto"
        :label="$t('operations.defect.report')" :disabled="busy" data-report-defect @click="defectOpen = true"
      />
      <p v-if="detail.editable && !detail.submittable" class="text-sm text-muted" :class="canReport ? '' : 'sm:mr-auto'">
        {{ $t(summary.approvalRequired ? 'operations.checklist.submitHint' : 'operations.checklist.submitHintNoApproval') }}
      </p>
      <UButton
        v-if="detail.reopenable" color="neutral" variant="outline" icon="i-lucide-undo-2" :label="$t('operations.checklist.reopen')"
        :loading="busy" class="shrink-0" data-reopen @click="act('reopen')"
      />
      <UButton
        v-if="detail.editable" icon="i-lucide-send" :label="$t('operations.checklist.submit')" :disabled="!detail.submittable"
        :loading="busy" class="shrink-0" data-submit @click="act('submit')"
      />
      <UButton
        v-if="detail.approvable" color="success" icon="i-lucide-badge-check" :label="$t('operations.checklist.approve')"
        :loading="busy" class="shrink-0" data-approve @click="act('approve')"
      />
    </div>

    <OperationsChecklistDefectForm v-model:open="defectOpen" :detail="detail" :today-path="todayPath" @saved="onDefectReported" @outdated="emit('outdated')" />
  </div>
</template>

<script lang="ts" setup>
import type { ChecklistDetail, ChecklistPoint, ChecklistItemResult } from '~/types/operations'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * A checklist of a day: check items, comment, report defects, confirm complete (completes it unless it needs approval);
 * approve and send back for operations administrators. A checklist of today not started yet (no id) is filled in through
 * `todayPath` by the position of the item: the first item creates it.
 */
const props = defineProps<{ detail: ChecklistDetail, todayPath?: string }>()
const emit = defineEmits<{ update: [detail: ChecklistDetail], defectReported: [], outdated: [] }>()

const { t } = useI18n()
const toast = useToast()
const { uses } = useClubsStore()
const { statusLabel, statusColor } = useOperations()
const { formatDay, formatWhen } = useMaintenance()

const summary = computed(() => props.detail.checklist)
const started = computed(() => !!summary.value.id)
const busy = ref(false)
const comments = reactive<Record<string, string>>({})
const defectOpen = ref(false)

/** The flight instructor chosen; without a choice the server takes the one of the day as they are when it is confirmed. */
const instructor = ref<string>(NO_SELECTION)
const instructorItems = computed(() => [
  { label: props.detail.dayInstructor
    ? t('operations.checklist.dayInstructor', { name: props.detail.dayInstructor.name ?? t('common.unknownUser') })
    : t('operations.checklist.noInstructor'), value: NO_SELECTION },
  ...props.detail.instructors.filter(person => person.id !== props.detail.dayInstructor?.id)
    .map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id }))
])
// the one chosen may have become the one of the day or none at all meanwhile
watch(instructorItems, (items) => {
  if (!items.some(item => item.value === instructor.value)) {
    instructor.value = NO_SELECTION
  }
})

// one button for the whole checklist; the dialog asks which item the defect is about
const canReport = computed(() => props.detail.editable && uses('DEFECTS'))

watch(() => props.detail.items, (items) => {
  items.forEach((item) => { comments[item.id] = item.comment ?? '' })
}, { immediate: true })

const send = async (item: ChecklistPoint, result: ChecklistItemResult | null, comment: string | null) => {
  busy.value = true
  const path = started.value ? `/operations/checklists/${summary.value.id}/items/${item.id}` : `${props.todayPath}/items/${item.position}`
  const { data, error } = await useAPI<ChecklistDetail>(path, { method: 'PUT', body: { result, comment } })
  busy.value = false
  if (error.value?.statusCode === 409 && !started.value) {
    // somebody else filled in the first item at the same moment: their checklist is loaded, fill it in there
    toast.add({ title: t('operations.checklist.startedMeanwhile'), icon: 'i-lucide-info', color: 'warning' })
    emit('outdated')
    return
  }
  if (error.value) {
    toast.add({ title: t('operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  emit('update', data.value as ChecklistDetail)
}

// a second click on the chosen result unchecks the item
const toggle = (item: ChecklistPoint, result: ChecklistItemResult) =>
  send(item, item.result === result ? null : result, comments[item.id] ?? null)

const saveComment = (item: ChecklistPoint) => {
  const comment = (comments[item.id] ?? '').trim()
  if (comment !== (item.comment ?? '')) {
    send(item, item.result, comment || null)
  }
}

const onDefectReported = (detail: ChecklistDetail) => {
  emit('update', detail)
  emit('defectReported')
}

const act = async (action: 'submit' | 'approve' | 'reopen') => {
  busy.value = true
  const { data, error } = await useAPI<ChecklistDetail>(`/operations/checklists/${summary.value.id}/${action}`, {
    method: 'POST', ...(action === 'submit' ? { body: { instructorId: instructor.value === NO_SELECTION ? null : instructor.value } } : {})
  })
  busy.value = false
  if (error.value) {
    toast.add({ title: t('operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  const result = data.value as ChecklistDetail
  const assigned = action === 'submit' ? result.checklist.instructor : null
  const message = action === 'submit' && result.checklist.status === 'COMPLETED' ? 'completeSuccess' : assigned ? 'assignSuccess' : `${action}Success`
  toast.add({ title: t(`operations.checklist.${message}`, { name: assigned?.name ?? t('common.unknownUser') }), icon: 'i-lucide-circle-check', color: 'primary' })
  emit('update', result)
}
</script>
