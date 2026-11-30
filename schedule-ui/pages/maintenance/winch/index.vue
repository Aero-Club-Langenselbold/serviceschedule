<template>
  <AppPage :title="$t('winch.title')" :description="$t('winch.description')" :error-message="errorMessage" width="lg">
    <template #actions>
      <template v-if="winch">
        <UButton icon="i-lucide-triangle-alert" color="warning" :label="$t('winch.defects.report')" data-report-defect @click="reportOpen = true" />
        <UButton :to="defectsPath" color="neutral" variant="outline" icon="i-lucide-list" data-winch-defects>
          {{ $t('winch.defects.list') }}
          <UBadge v-if="openDefects.length" color="warning" variant="subtle" size="sm" :label="String(openDefects.length)" />
        </UButton>
        <UButton
          :to="`/maintenance/logbook?aircraft=${winch.id}`" color="neutral" variant="outline" icon="i-lucide-notebook-pen"
          :label="$t('winch.logbook')" data-winch-logbook
        />
      </template>
      <UButton to="/maintenance/winch/history" color="neutral" variant="outline" icon="i-lucide-history" :label="$t('winch.history.open')" data-history-link />
      <UButton
        v-if="canManageMaintenance && !isKiosk" to="/maintenance/winch/settings" color="neutral" variant="outline" icon="i-lucide-settings"
        :label="$t('winch.settings.title')" data-settings-link
      />
    </template>

    <!-- open defects of the winch, compact; the defect book has the details -->
    <section v-if="winch" class="mb-6 rounded-xl border border-default bg-default p-4" data-open-defects>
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

    <MaintenanceWinchDay v-if="day" :detail="day" @update="day = $event" @reload="load" />
    <MaintenanceDefectForm v-if="winch" v-model:open="reportOpen" :aircraft-id="winch.id" @saved="loadDefects" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Defect } from '~/types/maintenance'
import type { WinchDay, WinchSettings } from '~/types/winch'

/** The page of today in the winch book: every member (also on the kiosk tablet) records incidents, photos and remarks. */
const { t } = useI18n()
const { canManageMaintenance, isKiosk } = storeToRefs(useUserStore())

const { isDefectOpen, priorityColor, priorityLabel, defectStatusColor, defectStatusLabel } = useMaintenance()

const MAX_LISTED = 5

const day = ref<WinchDay | null>(null)
const errorMessage = ref<string | null>(null)
// the equipment of the defect book that is the winch, chosen in the settings; without it the defect part is hidden
const winch = ref<WinchSettings['defectAircraft']>(null)
const defects = ref<Defect[]>([])
const reportOpen = ref(false)

const openDefects = computed(() => defects.value.filter(isDefectOpen))
const defectsPath = computed(() => `/maintenance/defects?aircraft=${winch.value?.id}`)

const loadDefects = async () => {
  if (!winch.value) {
    return
  }
  const { data } = await useAPI<Defect[]>(`/maintenance/defects?aircraftId=${winch.value.id}`, { method: 'GET' })
  defects.value = data.value ?? []
}

const loadWinch = async () => {
  const { data } = await useAPI<WinchSettings>('/maintenance/winch/settings', { method: 'GET' })
  winch.value = data.value?.defectAircraft ?? null
  await loadDefects()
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
  middleware: ['authenticated']
})
</script>
