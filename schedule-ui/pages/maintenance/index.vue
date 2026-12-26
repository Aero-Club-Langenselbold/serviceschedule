<template>
  <AppPage :title="$t(boards ? 'maintenance.title' : 'nav.maintenance.equipment')" :description="boards ? $t('maintenance.description') : $t('maintenance.equipmentDescription')" :error-message="errorMessage">
    <template #actions>
      <UButton v-if="uses('DEFECTS')" color="neutral" variant="outline" icon="i-lucide-triangle-alert" to="/maintenance/defects" :label="$t('nav.maintenance.defects')" />
      <UButton v-if="uses('DEFECTS') && canManageMaintenance" color="neutral" variant="outline" icon="i-lucide-map" to="/maintenance/defect-overview" :label="$t('nav.maintenance.defectOverview')" />
      <template v-if="boards && canManageMaintenance">
        <UButton color="neutral" variant="outline" icon="i-lucide-chart-gantt" to="/maintenance/schedule" :label="$t('nav.maintenance.schedule')" />
        <UButton color="neutral" variant="outline" icon="i-lucide-copy" to="/maintenance/templates" :label="$t('nav.maintenance.templates')" />
      </template>
      <UButton v-if="canManageAircraft" icon="i-lucide-plus" :label="$t('maintenance.aircraft.add')" data-add-aircraft @click="openForm(null)" />
    </template>

    <div v-if="loaded && !aircraft.length" class="rounded-xl border border-dashed border-default bg-default p-8 text-center">
      <UIcon name="i-lucide-plane" class="mx-auto mb-2 size-8 text-dimmed" />
      <p class="font-medium text-highlighted">{{ $t('maintenance.empty') }}</p>
      <p v-if="canManageAircraft" class="mt-1 text-sm text-muted">{{ $t('maintenance.emptyAdmin') }}</p>
    </div>

    <!-- grouped by category (none while there is no aircraft); headings only with more than one category -->
    <section v-for="group in groups" :key="group.category" :data-category="group.category" class="space-y-3">
      <h2 v-if="groups.length > 1" class="flex items-center gap-2 text-sm font-semibold text-muted uppercase">
        <UIcon :name="categoryIcon(group.category)" class="size-4" />{{ $t(`maintenance.categoryGroups.${group.category}`) }}
      </h2>
      <ul class="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <li v-for="item in group.aircraft" :key="item.id" :data-aircraft="item.id" class="flex h-full flex-col gap-4 rounded-xl border border-default bg-default p-4">
          <MaintenanceAircraftPhoto v-if="item.photoId" :aircraft-id="item.id" :photo-id="item.photoId" :alt="$t('maintenance.media.photoAlt', { name: item.registration })" />
          <div v-if="boards" class="flex items-start gap-1">
            <NuxtLink :to="`/maintenance/${item.id}`" class="-m-1 flex min-w-0 flex-1 items-start gap-3 rounded-lg p-1 hover:bg-elevated/60 focus-visible:outline-2 focus-visible:outline-primary">
              <span class="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
                <UIcon :name="categoryIcon(item.category)" class="size-5" />
              </span>
              <span class="min-w-0 flex-1">
                <span class="block truncate font-semibold text-highlighted">{{ item.registration }}</span>
                <span class="block truncate text-sm text-muted">{{ item.type }}</span>
              </span>
              <UIcon name="i-lucide-chevron-right" class="mt-1 size-4 shrink-0 text-dimmed" />
            </NuxtLink>
            <UButton v-if="canManageAircraft" color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('maintenance.aircraft.edit')" data-edit-aircraft @click="openForm(item)" />
          </div>
          <!-- without boards the equipment is also deleted here -->
          <div v-else class="flex items-start gap-3">
            <span class="flex size-10 shrink-0 items-center justify-center rounded-lg bg-primary/10 text-primary">
              <UIcon :name="categoryIcon(item.category)" class="size-5" />
            </span>
            <span class="min-w-0 flex-1">
              <span class="block truncate font-semibold text-highlighted">{{ item.registration }}</span>
              <span class="block truncate text-sm text-muted">{{ item.type }}</span>
            </span>
            <div v-if="canManageAircraft" class="flex shrink-0 gap-1">
              <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('maintenance.aircraft.edit')" data-edit-aircraft @click="openForm(item)" />
              <ConfirmationDialog
                variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
                :tooltip="$t('maintenance.aircraft.delete')" :modal-title="$t('maintenance.aircraft.deleteConfirm')"
                :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(item)"
              />
            </div>
          </div>

          <!-- every workshop visit has its own board: running and upcoming visits directly, finished ones on request -->
          <div v-if="boards" class="space-y-2">
            <p v-if="!upcoming(item).length" class="flex items-center gap-1.5 text-sm text-muted">
              <UIcon name="i-lucide-calendar-range" class="size-4 shrink-0" />{{ $t('maintenance.noPeriod') }}
            </p>
            <NuxtLink
              v-for="slot in visibleVisits(item)" :key="slot.id" :to="`/maintenance/${item.id}?visit=${slot.id}`" :data-visit="slot.id"
              class="block space-y-1.5 rounded-lg border border-default p-2.5 transition-colors hover:border-primary focus-visible:outline-2 focus-visible:outline-primary"
              :class="{ 'bg-elevated/50': isPast(slot) }"
            >
              <span class="flex items-center gap-1.5 text-sm" :class="isPast(slot) ? 'text-muted' : 'text-highlighted'">
                <UIcon :name="isPast(slot) ? 'i-lucide-calendar-check' : 'i-lucide-calendar-range'" class="size-4 shrink-0" />
                <span class="truncate">{{ formatPeriod(slot.startDate, slot.endDate) }}<template v-if="slot.note"> · {{ slot.note }}</template></span>
                <UBadge v-if="isRunning(slot)" color="primary" variant="subtle" size="sm" class="ml-auto shrink-0">{{ $t('maintenance.visits.running') }}</UBadge>
              </span>
              <template v-if="slot.taskCount">
                <span class="flex items-baseline justify-between gap-2 text-xs">
                  <span class="text-default">{{ $t('maintenance.progress', { done: slot.doneCount, total: slot.taskCount }) }}</span>
                  <span v-if="slot.signedCount" class="text-success">{{ $t('maintenance.signedProgress', { count: slot.signedCount }) }}</span>
                </span>
                <UProgress
                  :model-value="slot.stepDoneCount" :max="Math.max(slot.stepCount, 1)" size="xs"
                  :color="slot.stepCount && slot.stepDoneCount === slot.stepCount ? 'success' : 'primary'"
                  :aria-label="$t('maintenance.schedule.progress', { percent: progressPercent(slot) })"
                />
              </template>
              <span v-else class="block text-xs text-muted">{{ $t('maintenance.schedule.noTasks') }}</span>
            </NuxtLink>
            <UButton
              v-if="past(item).length" color="neutral" variant="link" size="sm" class="px-0" data-show-past
              :icon="showPast.has(item.id) ? 'i-lucide-chevron-up' : 'i-lucide-history'"
              :label="showPast.has(item.id) ? $t('maintenance.visits.hidePast') : $t('maintenance.visits.showPast', past(item).length)"
              @click="togglePast(item.id)"
            />
          </div>

          <div class="mt-auto flex flex-wrap items-center gap-2">
            <MaintenanceAircraftManualButton :aircraft-id="item.id" :category="item.category" :manual="item.manual" />
            <UButton
              v-if="boards && item.unscheduledTaskCount" :to="`/maintenance/${item.id}?visit=${NO_SELECTION}`" color="neutral" variant="outline" size="sm"
              icon="i-lucide-square-kanban" :label="$t('maintenance.unscheduledTasks', item.unscheduledTaskCount)"
            />
            <template v-if="uses('DEFECTS')">
              <UButton
                :to="`/maintenance/defects?aircraft=${item.id}`" :color="item.openDefectCount ? 'warning' : 'neutral'" :variant="item.openDefectCount ? 'subtle' : 'outline'" size="sm"
                icon="i-lucide-triangle-alert" :label="$t('maintenance.openDefects', item.openDefectCount)" data-card-defects
              />
              <UButton
                v-if="item.category === 'AIRCRAFT' && item.schema" :to="`/maintenance/defects?aircraft=${item.id}&show=map`" color="neutral" variant="outline" size="sm"
                icon="i-lucide-map" :label="$t('maintenance.schema.map.open')" data-card-map
              />
            </template>
          </div>
        </li>
      </ul>
    </section>

    <MaintenanceAircraftForm v-model:open="formOpen" :aircraft="edited" @saved="onSaved" @changed="fetchData" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Aircraft, WorkshopSlot } from '~/types/maintenance'
import { EQUIPMENT_CATEGORIES, NO_SELECTION, categoryIcon } from '~/composables/useMaintenance'

definePageMeta({
  help: 'maintenance/overview',
  modules: ['MAINTENANCE', 'DEFECTS', 'CHECKLISTS', 'WINCH'],
  middleware: ['authenticated']
})

const { t } = useI18n()
const toast = useToast()
const { canManageMaintenance, canManageAircraft } = storeToRefs(useUserStore())
const { uses } = useClubsStore()
// without the maintenance this is only the list of the equipment of defects, logbook, checklists and winch book
const boards = computed(() => uses('MAINTENANCE'))
const { formatPeriod, progressPercent } = useMaintenance()

const aircraft = ref<Aircraft[]>([])
const visits = ref<WorkshopSlot[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const formOpen = ref(false)
const edited = ref<Aircraft | null>(null)
const openForm = (item: Aircraft | null) => {
  edited.value = item
  formOpen.value = true
}

/** The cards by category, in the order the server sends them within a category. */
const groups = computed(() => EQUIPMENT_CATEGORIES
  .map(category => ({ category, aircraft: aircraft.value.filter(item => item.category === category) }))
  .filter(group => group.aircraft.length))

// ISO dates (YYYY-MM-DD) compare correctly as strings; today in local time
const todayIso = () => {
  const now = new Date()
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}-${String(now.getDate()).padStart(2, '0')}`
}
const today = ref(todayIso())
const isPast = (slot: WorkshopSlot) => slot.endDate < today.value
const isRunning = (slot: WorkshopSlot) => slot.startDate <= today.value && !isPast(slot)

const visitsOf = (item: Aircraft) => visits.value.filter(slot => slot.aircraftId === item.id)
const upcoming = (item: Aircraft) => visitsOf(item).filter(slot => !isPast(slot))
// latest finished visit first
const past = (item: Aircraft) => visitsOf(item).filter(isPast).reverse()

const showPast = ref(new Set<string>())
const togglePast = (id: string) => {
  const next = new Set(showPast.value)
  if (!next.delete(id)) {
    next.add(id)
  }
  showPast.value = next
}
const visibleVisits = (item: Aircraft) => showPast.value.has(item.id) ? [...upcoming(item), ...past(item)] : upcoming(item)

const fetchData = async () => {
  const [aircraftResult, visitResult] = await Promise.all([
    useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' }),
    boards.value ? useAPI<WorkshopSlot[]>('/maintenance/workshop', { method: 'GET' }) : null
  ])
  const failed = !!aircraftResult.error.value || !!visitResult?.error.value
  errorMessage.value = failed ? t('maintenance.loadError') : null
  aircraft.value = aircraftResult.data.value ?? []
  visits.value = visitResult?.data.value ?? []
  today.value = todayIso()
  loaded.value = !failed
}

// a new aircraft leads to its board, a changed one stays on this page
const onSaved = (saved: Aircraft) => boards.value && !edited.value ? navigateTo(`/maintenance/${saved.id}`) : fetchData()

const remove = async (item: Aircraft) => {
  const { error } = await useAPI(`/maintenance/aircraft/${item.id}`, { method: 'DELETE' })
  toast.add(error.value
    ? { title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' }
    : { title: t('maintenance.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
}

onMounted(fetchData)
</script>
