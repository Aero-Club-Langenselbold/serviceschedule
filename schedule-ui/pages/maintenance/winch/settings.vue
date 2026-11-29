<template>
  <AppPage
    :title="$t('winch.settings.title')" :description="$t('winch.settings.description')" :error-message="errorMessage" width="lg"
    back="/maintenance/winch" :back-label="$t('winch.title')"
  >
    <div v-if="settings" class="grid gap-6 lg:grid-cols-2">
      <section class="rounded-xl border border-default bg-default p-4 lg:col-span-2" data-defect-aircraft>
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('winch.settings.defectAircraft') }}</h2>
        <p class="mt-1 text-sm text-muted">{{ $t('winch.settings.defectAircraftHint') }}</p>
        <UFormField :label="$t('winch.settings.defectAircraftLabel')" class="mt-4 sm:max-w-sm">
          <USelect
            :model-value="settings.defectAircraft?.id ?? NO_SELECTION" :items="aircraftItems" class="w-full" :loading="savingLink"
            data-defect-aircraft-select @update:model-value="linkAircraft"
          />
        </UFormField>
      </section>
      <MaintenanceWinchOptionList
        kind="ropes" :options="settings.ropes" :title="$t('winch.settings.ropes')" :hint="$t('winch.settings.ropesHint')"
        :placeholder="$t('winch.settings.newRope')" @update="settings = $event"
      />
      <MaintenanceWinchOptionList
        kind="incident-types" :options="settings.incidentTypes" :title="$t('winch.settings.incidentTypes')"
        :hint="$t('winch.settings.incidentTypesHint')" :placeholder="$t('winch.settings.newIncidentType')" @update="settings = $event"
      />
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import { NO_SELECTION } from '~/composables/useMaintenance'
import type { Aircraft } from '~/types/maintenance'
import type { WinchSettings } from '~/types/winch'

/** Ropes of the winch and kinds of incidents of the winch book; for maintenance administrators. */
const { t } = useI18n()

const toast = useToast()

const settings = ref<WinchSettings | null>(null)
const errorMessage = ref<string | null>(null)
const aircraft = ref<Aircraft[]>([])
const savingLink = ref(false)

const aircraftItems = computed(() => [
  { label: t('winch.settings.noDefectAircraft'), value: NO_SELECTION },
  ...aircraft.value.map(item => ({ label: `${item.registration} · ${item.type}`, value: item.id }))
])

/** Links the winch book to the equipment of the defect book that is the winch. */
const linkAircraft = async (value: string) => {
  savingLink.value = true
  const { data, error } = await useAPI<WinchSettings>('/maintenance/winch/settings/defect-aircraft', {
    method: 'PUT', body: { aircraftId: value === NO_SELECTION ? null : value }
  })
  savingLink.value = false
  if (error.value) {
    toast.add({ title: t('winch.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  settings.value = data.value as WinchSettings
  toast.add({ title: t('winch.settings.defectAircraftSaved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

onMounted(async () => {
  const [{ data, error }, aircraftResult] = await Promise.all([
    useAPI<WinchSettings>('/maintenance/winch/settings', { method: 'GET' }),
    useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' })
  ])
  aircraft.value = aircraftResult.data.value ?? []
  if (error.value) {
    errorMessage.value = t('winch.loadError')
    return
  }
  settings.value = data.value as WinchSettings
})

definePageMeta({
  middleware: ['authenticated', 'maintenance-admin']
})
</script>
