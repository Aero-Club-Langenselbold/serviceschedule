<template>
  <AppPage
    :title="$t('nav.maintenance.defectOverview')" :description="$t('maintenance.schema.overview.description')"
    :back="equipmentPage" :back-label="equipmentLabel" :error-message="errorMessage" width="full"
  >
    <template #actions>
      <UButton color="neutral" variant="outline" icon="i-lucide-triangle-alert" to="/maintenance/defects" :label="$t('nav.maintenance.defects')" />
    </template>

    <p v-if="loaded && !aircraft.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">{{ $t('maintenance.schema.overview.empty') }}</p>
    <div v-else class="space-y-4">
      <MaintenanceDefectOverview v-for="item in aircraft" :key="item.id" :aircraft="item" :defects="defects" @open="openDefect" @edit="editAircraft(item)" />
    </div>

    <MaintenanceDefectDetail v-model:open="detailOpen" :defect-id="openDefectId" @changed="fetchData" @deleted="fetchData" @edit="editDefect" />
    <MaintenanceDefectForm v-model:open="defectFormOpen" :aircraft-id="editedDefect?.aircraftId" :defect="editedDefect" @saved="onDefectSaved" />
    <MaintenanceAircraftForm v-model:open="aircraftFormOpen" :aircraft="editedAircraft" @saved="fetchData" @changed="fetchData" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Aircraft, Defect, DefectDetail } from '~/types/maintenance'

definePageMeta({
  help: 'maintenance/defects',
  modules: ['DEFECTS'],
  middleware: ['authenticated', 'maintenance-admin']
})

const { t } = useI18n()
const { to: equipmentPage, label: equipmentLabel } = useEquipmentPage()

const aircraft = ref<Aircraft[]>([])
const defects = ref<Defect[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)

const fetchData = async () => {
  const [aircraftResult, defectResult] = await Promise.all([
    useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' }),
    useAPI<Defect[]>('/maintenance/defects', { method: 'GET' })
  ])
  if (aircraftResult.error.value || defectResult.error.value) {
    // what was loaded before stays, an empty drawing would look like an aircraft without defects
    errorMessage.value = t('maintenance.loadError')
    return
  }
  errorMessage.value = null
  // only aircraft are drawn, vehicles and other equipment are in the defect book
  aircraft.value = (aircraftResult.data.value ?? []).filter(item => item.category === 'AIRCRAFT')
  defects.value = defectResult.data.value ?? []
  loaded.value = true
}

const detailOpen = ref(false)
const openDefectId = ref<string | null>(null)
const openDefect = (id: string) => {
  openDefectId.value = id
  detailOpen.value = true
}

const defectFormOpen = ref(false)
const editedDefect = ref<Defect | null>(null)
const editDefect = (defect: Defect) => {
  detailOpen.value = false
  editedDefect.value = defect
  defectFormOpen.value = true
}
const onDefectSaved = async (detail: DefectDetail) => {
  openDefect(detail.defect.id)
  await fetchData()
}

const aircraftFormOpen = ref(false)
const editedAircraft = ref<Aircraft | null>(null)
const editAircraft = (item: Aircraft) => {
  editedAircraft.value = item
  aircraftFormOpen.value = true
}

onMounted(fetchData)
</script>
