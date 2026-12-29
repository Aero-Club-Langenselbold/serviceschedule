<template>
  <div class="space-y-6" data-flight-preparation-settings>
    <Messages v-if="errorMessage" :error-message="errorMessage" :success-message="null" />
    <template v-if="status">
      <UAlert v-if="!status.encryptionAvailable" color="warning" variant="subtle" icon="i-lucide-lock-open" :description="$t('settings.vf.noEncryption')" data-no-encryption />
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t(`settings.sections.${section}`) }}</h2>
          <HelpButton :topic="section === 'weather' ? 'operations/flight-preparation-settings#weather' : section === 'maps' ? 'operations/flight-preparation-settings#maps' : section === 'aircraft' ? 'operations/flight-preparation-settings#aircraft' : 'operations/flight-preparation-settings#openaip'" />
        </div>
        <p class="text-sm text-muted">{{ $t(`flightPrep.settings.intro.${section}`) }}</p>
        <ULink v-if="section === 'maps'" to="/flight-preparation/privacy" class="text-sm underline">{{ $t('flightPrep.privacy.link') }}</ULink>
      </div>
      <!-- only hidden, so what was typed into another section stays -->
      <FlightPrepInterfaceCard
        v-for="item in status.interfaces" v-show="SECTION_OF[item.kind] === section" :key="item.kind" :status="item" :encryption-available="status.encryptionAvailable" @changed="value => status = value"
      />
      <SettingsFlightAircraft v-show="section === 'aircraft'" />
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { FlightPreparationSettingsSection, InterfaceKind, Interfaces } from '~/types/flight-preparation'

/** Where the flight preparation gets its maps and data from, for its administrators. Keys are write only. */
defineProps<{ section: FlightPreparationSettingsSection }>()

const SECTION_OF: Record<InterfaceKind, FlightPreparationSettingsSection> = {
  OPENAIP: 'aviationData', AIP_LINK: 'aviationData', DWD: 'weather', OPEN_METEO: 'weather', AVIATION_WEATHER: 'weather', BASE_MAP: 'maps', TERRAIN: 'maps'
}
const POLL_MS = 3000

const { t } = useI18n()
const status = ref<Interfaces | null>(null)
const errorMessage = ref<string | null>(null)

const load = async () => {
  const { data, error } = await useAPI<Interfaces>('/flight-preparation/settings', { method: 'GET' })
  if (error.value || !data.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  errorMessage.value = null
  status.value = data.value
}
onMounted(load)

// follows an import until it is through
let timer: ReturnType<typeof setTimeout> | undefined
watch(status, value => {
  clearTimeout(timer)
  if (value?.interfaces.some(item => item.loading)) timer = setTimeout(load, POLL_MS)
})
onBeforeUnmount(() => clearTimeout(timer))
</script>
