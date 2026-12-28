<template>
  <AppPage
    :title="title" :description="today ? `${today.registration} · ${today.aircraftType}` : undefined" :error-message="errorMessage"
    back="/operations" :back-label="$t('operations.overview.title')" width="md"
  >
    <template v-if="today" #actions>
      <UButton
        v-if="canManageChecklists" :to="`/operations/print/${today.aircraftId}/${today.kind.toLowerCase()}`"
        color="neutral" variant="outline" icon="i-lucide-qr-code" :label="$t('operations.print.open')"
      />
    </template>

    <template v-if="today">
      <!-- what is known to be wrong with the aircraft, before and while it is checked -->
      <OperationsOpenDefects ref="openDefects" :aircraft-id="today.aircraftId" class="mb-6" />
      <!-- there is no start: until the first item is filled in, the items of the template are shown ready to fill in -->
      <OperationsChecklistView
        v-if="detail" :detail="detail" :today-path="todayPath" @update="today.checklist = $event" @defect-reported="openDefects?.load()" @outdated="load"
      />
      <p v-else class="text-sm text-muted" data-no-template>{{ $t('operations.today.noTemplate') }}</p>
    </template>
  </AppPage>
</template>

<script lang="ts" setup>
import type { ChecklistDetail, TodayChecklist } from '~/types/operations'

/**
 * Target of the QR code: always the checklist of the current day of an aircraft and kind. A checklist nobody has filled
 * in yet does not exist: the page shows the items of the template, and the first one filled in creates it.
 */
const route = useRoute()
const { t } = useI18n()
const { kindLabel } = useOperations()
const { canManageChecklists } = storeToRefs(useUserStore())

const kind = computed(() => parseKind(route.params.kind))
const today = ref<TodayChecklist | null>(null)
const errorMessage = ref<string | null>(null)
const openDefects = useTemplateRef<{ load: () => Promise<void> }>('openDefects')

const todayPath = computed(() => `/operations/aircraft/${route.params.aircraftId}/checklists/${kind.value}/today`)

/** The checklist of today, or the items of the template as a checklist not started yet (no id, nothing filled in). */
const detail = computed<ChecklistDetail | null>(() => {
  const value = today.value
  if (!value) {
    return null
  }
  if (value.checklist) {
    return value.checklist
  }
  if (!value.templateItems) {
    return null
  }
  return {
    checklist: {
      id: '', aircraftId: value.aircraftId, registration: value.registration, aircraftType: value.aircraftType, kind: value.kind, date: value.date,
      status: 'IN_PROGRESS', approvalRequired: value.approvalRequired, createdBy: null, createdAt: '', submittedBy: null, submittedAt: null, instructor: null, approvedBy: null, approvedAt: null,
      itemCount: value.templateItems.length, checkedCount: 0, notOkCount: 0
    },
    items: value.templateItems.map((text, position) => ({
      id: `draft-${position}`, position, text, result: null, comment: null, checkedBy: null, checkedAt: null, defect: null
    })),
    editable: true, submittable: false, approvable: false, reopenable: false, dayInstructor: null, instructors: []
  }
})

const title = computed(() => kind.value ? kindLabel(kind.value) : t('operations.overview.title'))

const load = async () => {
  if (!kind.value) {
    errorMessage.value = t('operations.notFound')
    return
  }
  const { data, error } = await useAPI<TodayChecklist>(`/operations/aircraft/${route.params.aircraftId}/checklists/${kind.value}/today`, { method: 'GET' })
  if (error.value) {
    errorMessage.value = error.value.statusCode === 404 ? t('operations.notFound') : t('operations.loadError')
    return
  }
  errorMessage.value = null
  today.value = data.value as TodayChecklist
}

watch(() => route.fullPath, load)
onMounted(load)

definePageMeta({
  help: 'operations/checklists',
  modules: ['CHECKLISTS'],
  middleware: ['authenticated']
})
</script>
