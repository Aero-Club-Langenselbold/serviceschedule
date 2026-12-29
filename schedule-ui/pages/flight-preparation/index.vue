<template>
  <AppPage :title="$t('flightPrep.title')" :description="$t('flightPrep.description')" width="full" :error-message="errorMessage">
    <template #actions>
      <UButton to="/flight-preparation/privacy" color="neutral" variant="outline" icon="i-lucide-shield" :label="$t('flightPrep.privacy.link')" data-privacy-link />
      <UButton v-if="canManageFlightPreparation" to="/settings?tab=flightPreparation" color="neutral" variant="outline" icon="i-lucide-settings" :label="$t('nav.settings')" data-flight-prep-settings />
    </template>

    <div v-if="info" class="space-y-4">
      <UAlert color="warning" variant="subtle" icon="i-lucide-triangle-alert" data-disclaimer>
        <template #description>
          {{ $t('flightPrep.disclaimer') }}
          <ULink v-if="info.aipLink" :to="info.aipLink" target="_blank" rel="noopener noreferrer" class="underline" data-aip-link>{{ $t('flightPrep.aipLink') }}</ULink>
        </template>
      </UAlert>
      <UAlert v-if="dataWarning" color="error" variant="subtle" icon="i-lucide-database" :description="$t(dataWarning)" data-aviation-warning />

      <UCard v-if="!given" :ui="{ root: 'rounded-xl' }" data-map-consent>
        <div class="space-y-3">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('flightPrep.consent.title') }}</h2>
          <p>{{ $t('flightPrep.consent.text') }}</p>
          <ul class="list-disc pl-5"><li v-for="host in hosts" :key="host">{{ host }}</li></ul>
          <p><ULink to="/flight-preparation/privacy" class="underline">{{ $t('flightPrep.privacy.link') }}</ULink></p>
          <UButton size="lg" icon="i-lucide-map" :label="$t('flightPrep.consent.load')" data-load-map @click="agree" />
        </div>
      </UCard>
      <template v-else>
        <div class="flex items-start gap-2">
          <FlightPrepSearch v-if="info.aviation.enabled" class="max-w-xl flex-1" @choose="goTo" />
          <UButton class="lg:hidden" size="lg" color="neutral" variant="outline" icon="i-lucide-layers" :label="$t('flightPrep.layers.title')" :aria-expanded="layersOpen" data-toggle-layers @click="layersOpen = !layersOpen" />
        </div>
        <div class="grid items-start gap-4 lg:grid-cols-[18rem_1fr]">
          <FlightPrepLayers v-model="layers" :class="{ 'max-lg:hidden': !layersOpen }" :aviation="info.aviation.enabled" :relief="!!info.terrain" />
          <!-- leaves room beside the map to scroll the page with a finger -->
          <FlightPrepMap ref="map" :info="info" :layers="layers" class="h-[70dvh] min-h-96 overflow-hidden rounded-xl border border-default" @select="value => selection = value">
            <FlightPrepSelection
              v-if="selection" :selection="selection" class="absolute inset-x-2 bottom-2 z-10 max-h-[60%] sm:inset-x-auto sm:right-14 sm:top-2 sm:bottom-auto sm:max-h-[calc(100%-3.5rem)] sm:w-80"
              @close="selection = null"
            />
          </FlightPrepMap>
        </div>
      </template>
      <p v-if="info.aviation.enabled && info.aviation.loadedAt" class="text-sm text-muted" data-aviation-loaded>
        {{ $t('flightPrep.loadedAt', { time: formatTimes(info.aviation.loadedAt, $t('app.dateLocale')) }) }}
        <ULink to="https://www.openaip.net" target="_blank" rel="noopener noreferrer" class="underline">openAIP</ULink> (CC BY-NC 4.0)
      </p>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { MapInfo, MapSelection, Place } from '~/types/flight-preparation'

/** The map of the flight preparation. The maps come from their providers directly, so they are only loaded after agreeing. */
const { t } = useI18n()
const { canManageFlightPreparation } = storeToRefs(useUserStore())

definePageMeta({
  help: 'operations/flight-preparation',
  modules: ['FLIGHT_PREPARATION'],
  middleware: ['authenticated']
})

const info = ref<MapInfo | null>(null)
const errorMessage = ref<string | null>(null)
const { hosts, given, agree } = useMapConsent(info)
const layers = useMapLayers()
const layersOpen = ref(false)
const selection = ref<MapSelection | null>(null)
const map = useTemplateRef<{ goTo: (place: Place) => void }>('map')

const dataWarning = computed(() => {
  const aviation = info.value?.aviation
  return !aviation ? null : !aviation.enabled ? 'flightPrep.noAviation' : !aviation.loadedAt ? 'flightPrep.neverLoaded' : aviation.outdated ? 'flightPrep.outdated' : null
})

const goTo = (place: Place) => {
  selection.value = null
  map.value?.goTo(place)
}

const { data, error } = await useAPI<MapInfo>('/flight-preparation/map', { method: 'GET' })
if (error.value || !data.value) {
  errorMessage.value = t('flightPrep.loadError')
} else {
  info.value = data.value
}
</script>
