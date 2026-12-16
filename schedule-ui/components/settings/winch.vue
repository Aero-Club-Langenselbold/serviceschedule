<template>
  <div data-winch-settings>
    <Messages :error-message="errorMessage" :success-message="null" />
    <div v-if="settings">
      <div v-show="shows('links')" class="space-y-6">
        <section v-if="uses(...LINKED)" class="rounded-xl border border-default bg-default p-4" data-defect-aircraft>
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('winch.settings.defectAircraft') }}</h2>
          <p class="mt-1 text-sm text-muted">{{ $t('winch.settings.defectAircraftHint') }}</p>
          <UFormField :label="$t('winch.settings.defectAircraftLabel')" class="mt-4 sm:max-w-sm">
            <USelect
              :model-value="settings.defectAircraft?.id ?? NO_SELECTION" :items="aircraftItems" class="w-full" :loading="savingLink"
              data-defect-aircraft-select @update:model-value="linkAircraft"
            />
          </UFormField>
        </section>
        <section class="rounded-xl border border-default bg-default p-4" data-winch-driver-service>
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('winch.settings.winchDriverService') }}</h2>
          <p class="mt-1 text-sm text-muted">{{ $t('winch.settings.winchDriverServiceHint') }}</p>
          <UFormField :label="$t('winch.settings.winchDriverServiceLabel')" class="mt-4 sm:max-w-sm">
            <USelect
              :model-value="settings.winchDriverService?.id ?? NO_SELECTION" :items="serviceItems" class="w-full" :loading="savingService"
              data-winch-driver-service-select @update:model-value="chooseService"
            />
          </UFormField>
        </section>
      </div>
      <MaintenanceWinchOptionList
        v-show="shows('ropes')" kind="ropes" :options="settings.ropes" :title="$t('winch.settings.ropes')" :hint="$t('winch.settings.ropesHint')"
        :placeholder="$t('winch.settings.newRope')" @update="settings = $event"
      />
      <MaintenanceWinchOptionList
        v-show="shows('incidentTypes')" kind="incident-types" :options="settings.incidentTypes" :title="$t('winch.settings.incidentTypes')"
        :hint="$t('winch.settings.incidentTypesHint')" :placeholder="$t('winch.settings.newIncidentType')" @update="settings = $event"
      />
      <SettingsWinchLogbookTexts v-if="uses('LOGBOOK')" v-show="shows('texts')" :texts="settings.logbookTexts" @update="settings = $event" />
    </div>
  </div>
</template>

<script lang="ts" setup>
import { NO_SELECTION } from '~/composables/useMaintenance'
import type { ClubModule } from '~/composables/useModules'
import type { Aircraft } from '~/types/maintenance'
import type { WinchSettings, WinchSettingsSection } from '~/types/winch'

/**
 * Ropes of the winch, kinds of incidents, the link to the defect book, the service of the winch drivers and the texts of
 * the logbook; for maintenance and operations administrators. Shows the given section, without one all of them.
 */
const props = defineProps<{ section?: string }>()
const shows = (section: WinchSettingsSection) => !props.section || props.section === section

const { t } = useI18n()
const { groupedAircraftItems } = useMaintenance()

const toast = useToast()
const { uses } = useClubsStore()
// what the link to the equipment is good for
const LINKED: ClubModule[] = ['DEFECTS', 'LOGBOOK', 'CHECKLISTS', 'INVENTORY']

const settings = ref<WinchSettings | null>(null)
const errorMessage = ref<string | null>(null)
const aircraft = ref<Aircraft[]>([])
const savingLink = ref(false)
const savingService = ref(false)

const serviceItems = computed(() => [
  { label: t('winch.settings.noWinchDriverService'), value: NO_SELECTION },
  ...(settings.value?.services ?? []).map(service => ({ label: service.name, value: service.id }))
])

/** Chooses the service winch instructors need. */
const chooseService = async (value: string) => {
  savingService.value = true
  const { data, error } = await useAPI<WinchSettings>('/maintenance/winch/settings/winch-driver-service', {
    method: 'PUT', body: { serviceId: value === NO_SELECTION ? null : value }
  })
  savingService.value = false
  if (error.value) {
    toast.add({ title: t('winch.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  settings.value = data.value as WinchSettings
  toast.add({ title: t('winch.settings.winchDriverServiceSaved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

const aircraftItems = computed(() => [
  [{ label: t('winch.settings.noDefectAircraft'), value: NO_SELECTION }],
  ...groupedAircraftItems(aircraft.value, item => ({ label: `${item.registration} · ${item.type}`, value: item.id }))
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
</script>
