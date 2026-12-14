<template>
  <AppPage :title="$t('winch.title')" :description="$t('winch.description')" :error-message="errorMessage" width="lg">
    <template #actions>
      <template v-if="winch">
        <UButton v-if="uses('DEFECTS')" icon="i-lucide-triangle-alert" color="warning" :label="$t('winch.defects.report')" data-report-defect @click="reportOpen = true" />
        <UButton v-if="uses('DEFECTS')" :to="defectsPath" color="neutral" variant="outline" icon="i-lucide-list" data-winch-defects>
          {{ $t('winch.defects.list') }}
          <UBadge v-if="openDefects.length" color="warning" variant="subtle" size="sm" :label="String(openDefects.length)" />
        </UButton>
        <UButton
          v-if="uses('LOGBOOK')" :to="`/maintenance/logbook?aircraft=${winch.id}`" color="neutral" variant="outline" icon="i-lucide-notebook-pen"
          :label="$t('winch.logbook')" data-winch-logbook
        />
      </template>
      <!-- material for incidents comes from the inventory (in the kiosk the winch operation has no bar of areas), filtered to the winch -->
      <UButton v-if="uses('INVENTORY')" :to="inventoryPath" color="neutral" variant="outline" icon="i-lucide-package" :label="$t('nav.maintenance.inventory')" data-winch-inventory />
      <UButton
        v-if="canManageWinch && !isKiosk" to="/settings?tab=winch" color="neutral" variant="outline" icon="i-lucide-settings"
        :label="$t('winch.settings.title')" data-settings-link
      />
    </template>

    <!-- earlier days are in the logbook of the winch, which needs the link to the winch -->
    <UAlert
      v-if="settingsLoaded && !winch && uses('DEFECTS', 'LOGBOOK', 'CHECKLISTS')" class="mb-6" color="neutral" variant="subtle" icon="i-lucide-notebook-pen"
      :description="canManageWinch && !isKiosk ? $t('winch.unlinkedAdmin') : $t('winch.unlinked')" data-winch-unlinked
    />

    <!-- open defects of the winch, compact; the defect book has the details -->
    <section v-if="winch && uses('DEFECTS')" class="mb-6 rounded-xl border border-default bg-default p-4" data-open-defects>
      <h2 class="font-semibold text-highlighted">{{ $t('winch.defects.openTitle') }}</h2>
      <p v-if="!openDefects.length" class="mt-2 text-sm text-muted">{{ $t('winch.defects.none') }}</p>
      <ul v-else class="mt-2 divide-y divide-default">
        <li v-for="defect in openDefects.slice(0, MAX_LISTED)" :key="defect.id" :data-defect="defect.id">
          <NuxtLink :to="`${defectsPath}&defect=${defect.id}`" class="flex flex-wrap items-center gap-2 py-2 hover:text-primary">
            <span class="min-w-0 flex-1 truncate font-medium">{{ defect.title }}</span>
            <UBadge :color="priorityColor(defect.priority)" variant="subtle" size="sm" :label="priorityLabel(defect.priority)" />
            <UBadge :color="defectStatusColor(defect)" variant="subtle" size="sm" :label="defectStatusLabel(defect)" />
          </NuxtLink>
        </li>
      </ul>
      <UButton
        v-if="openDefects.length > MAX_LISTED" :to="defectsPath" color="neutral" variant="link" size="sm" class="mt-1 px-0"
        :label="$t('winch.defects.more', { count: openDefects.length })"
      />
    </section>

    <!-- the operations checklists of the winch (start/end of operations), only the kinds that have a template -->
    <section v-if="checklistKinds.length" class="mb-6 rounded-xl border border-default bg-default p-4" data-winch-checklists>
      <h2 class="font-semibold text-highlighted">{{ $t('winch.checklists.title') }}</h2>
      <ul class="mt-2 divide-y divide-default">
        <li v-for="kind in checklistKinds" :key="kind" class="flex flex-wrap items-center gap-2 py-2" :data-checklist-kind="kind">
          <div class="min-w-0 flex-1">
            <p class="font-medium">{{ kindLabel(kind) }}</p>
            <p v-if="todayChecklist(kind)" class="text-sm text-muted">
              {{ $t('operations.checklist.progress', { checked: todayChecklist(kind)!.checkedCount, total: todayChecklist(kind)!.itemCount }) }}
            </p>
          </div>
          <UBadge
            v-if="todayChecklist(kind)" :color="statusColor(todayChecklist(kind)!.status)" variant="subtle" size="sm"
            :label="statusLabel(todayChecklist(kind)!.status)"
          />
          <UBadge v-else color="neutral" variant="outline" size="sm" :label="$t('operations.overview.notStarted')" />
          <UButton :to="todayPath(winch!.id, kind)" icon="i-lucide-clipboard-check" :label="$t('winch.checklists.open')" data-open-checklist />
        </li>
      </ul>
    </section>

    <MaintenanceWinchDay v-if="day" :detail="day" @update="day = $event" @reload="load" />
    <MaintenanceDefectForm v-if="winch && uses('DEFECTS')" v-model:open="reportOpen" :aircraft-id="winch.id" @saved="loadDefects" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Defect } from '~/types/maintenance'
import type { AircraftChecklists, ChecklistKind, OperationsOverview } from '~/types/operations'
import type { WinchDay, WinchSettings } from '~/types/winch'

/** The page of today in the winch book: every member (also on the kiosk tablet) records incidents, photos and remarks. */
const { t } = useI18n()
const { canManageWinch, isKiosk } = storeToRefs(useUserStore())
const { uses } = useClubsStore()

const { kindLabel, statusLabel, statusColor } = useOperations()
const { isDefectOpen, priorityColor, priorityLabel, defectStatusColor, defectStatusLabel } = useMaintenance()

const MAX_LISTED = 5

const day = ref<WinchDay | null>(null)
const errorMessage = ref<string | null>(null)
// the equipment of the defect book that is the winch, chosen in the settings; without it the defect part is hidden
const winch = ref<WinchSettings['defectAircraft']>(null)
const settingsLoaded = ref(false)
const defects = ref<Defect[]>([])
const reportOpen = ref(false)
// the checklists of the winch in the operations overview (templates and today's state)
const checklists = ref<AircraftChecklists | null>(null)

const checklistKinds = computed(() => CHECKLIST_KINDS.filter(kind =>
  (kind === 'START' ? checklists.value?.startTemplate : checklists.value?.endTemplate) != null))
const todayChecklist = (kind: ChecklistKind) => kind === 'START' ? checklists.value?.todayStart : checklists.value?.todayEnd

const openDefects = computed(() => defects.value.filter(isDefectOpen))
const defectsPath = computed(() => `/maintenance/defects?aircraft=${winch.value?.id}`)
// filtered to what fits the winch while the book is linked to it
const inventoryPath = computed(() => winch.value ? `/maintenance/inventory?aircraft=${winch.value.id}` : '/maintenance/inventory')

const loadDefects = async () => {
  if (!winch.value || !uses('DEFECTS')) {
    return
  }
  const { data } = await useAPI<Defect[]>(`/maintenance/defects?aircraftId=${winch.value.id}`, { method: 'GET' })
  defects.value = data.value ?? []
}

const loadWinch = async () => {
  const { data } = await useAPI<WinchSettings>('/maintenance/winch/settings', { method: 'GET' })
  winch.value = data.value?.defectAircraft ?? null
  settingsLoaded.value = true
  await Promise.all([loadDefects(), loadChecklists()])
}

const loadChecklists = async () => {
  if (!winch.value || !uses('CHECKLISTS')) {
    return
  }
  const { data } = await useAPI<OperationsOverview>('/operations/overview', { method: 'GET' })
  checklists.value = data.value?.aircraft.find(aircraft => aircraft.aircraftId === winch.value?.id) ?? null
}

const load = async () => {
  const { data, error } = await useAPI<WinchDay>('/maintenance/winch/days/today', { method: 'GET' })
  if (error.value) {
    errorMessage.value = t('winch.loadError')
    return
  }
  errorMessage.value = null
  day.value = data.value as WinchDay
}

onMounted(() => Promise.all([load(), loadWinch()]))

definePageMeta({
  help: 'operations/winch',
  modules: ['WINCH'],
  middleware: ['authenticated', 'winch-book']
})
</script>
