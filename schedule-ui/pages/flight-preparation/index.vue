<template>
  <AppPage :title="$t('flightPrep.title')" :description="$t('flightPrep.description')" width="full" :error-message="errorMessage">
    <template #actions>
      <UButton to="/flight-preparation/privacy" color="neutral" variant="outline" icon="i-lucide-shield" :label="$t('flightPrep.privacy.link')" data-privacy-link />
      <UButton to="/flight-preparation/calculation" color="neutral" variant="outline" icon="i-lucide-calculator" :label="$t('flightPrep.sheet.title')" data-calculation-link />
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
        <div class="flex flex-wrap items-start gap-2">
          <FlightPrepSearch v-if="info.aviation.enabled" class="min-w-48 max-w-xl flex-1" @choose="goTo" />
          <UButton class="lg:hidden" size="lg" color="neutral" variant="outline" icon="i-lucide-layers" :label="$t('flightPrep.layers.title')" :aria-expanded="layersOpen" data-toggle-layers @click="layersOpen = !layersOpen" />
          <UButton size="lg" :color="planning ? 'primary' : 'neutral'" :variant="planning ? 'solid' : 'outline'" icon="i-lucide-map-pin-plus" :label="$t('flightPrep.route.plan')" :aria-pressed="planning" data-plan-route @click="togglePlanning" />
          <UButton v-if="content.points.some(hasPosition)" size="lg" color="neutral" variant="outline" icon="i-lucide-maximize" :label="$t('flightPrep.route.show')" data-show-route @click="map?.showRoute()" />
        </div>
        <p v-if="planning" class="text-sm text-muted" role="status" data-planning-hint>{{ $t('flightPrep.route.planHint') }}</p>
        <FlightPrepForecastBar v-if="available" :wind="wind" :wind-failed="windFailed" :thermal-map-failed="thermalMapFailed" />
        <div class="grid items-start gap-4 lg:grid-cols-[18rem_1fr]">
          <FlightPrepLayers v-model="layers" :class="{ 'max-lg:hidden': !layersOpen }" :aviation="info.aviation.enabled" :relief="!!info.terrain" />
          <!-- leaves room beside the map to scroll the page with a finger -->
          <FlightPrepMap ref="map" :info="info" :layers="layers" :route="content.points" :planning="planning" :wind="windView" :thermal="thermalView" class="h-[70dvh] min-h-96 overflow-hidden rounded-xl border border-default" @select="value => selection = value" @add="placeNext" @move="placePoint" @wind="showWind" @thermal="thermalShown">
            <FlightPrepSelection
              v-if="selection" :selection="selection" :weather="available" class="absolute inset-x-2 bottom-2 z-10 max-h-[60%] sm:inset-x-auto sm:right-14 sm:top-2 sm:bottom-auto sm:max-h-[calc(100%-3.5rem)] sm:w-80"
              @close="selection = null" @airfield="addAirfield" @weather="showWeather"
            />
          </FlightPrepMap>
        </div>
      </template>
      <FlightPrepWeatherPanel v-if="weatherPlace" ref="weather" :place="weatherPlace" class="scroll-mt-20" @close="weatherPlace = null" />
      <FlightPrepRoutePanel v-if="given || !blank" :aviation="info.aviation.enabled && !!info.aviation.loadedAt" />
      <p v-if="info.aviation.enabled && info.aviation.loadedAt" class="text-sm text-muted" data-aviation-loaded>
        {{ $t('flightPrep.loadedAt', { time: formatTimes(info.aviation.loadedAt, $t('app.dateLocale')) }) }}
        <ULink to="https://www.openaip.net" target="_blank" rel="noopener noreferrer" class="underline">openAIP</ULink> (CC BY-NC 4.0)
      </p>
      <p class="text-sm"><ULink to="/flight-preparation/sources" class="underline" data-sources-link>{{ $t('flightPrep.sources.title') }}</ULink></p>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { MapInfo, MapSelection, Place, PlacedAirfield, WeatherPlace, WindMap } from '~/types/flight-preparation'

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
const map = useTemplateRef<{ goTo: (place: Place) => void, showRoute: () => void }>('map')

const { content, blank, placeNext, placePoint } = useRoutePlan()
/** While planning a touch sets the next place instead of showing what is there. */
const planning = ref(false)
const togglePlanning = () => {
  planning.value = !planning.value
  selection.value = null
}

const { timeline, thermals, thermalStep, step, view, available, windAvailable, load: loadForecast } = useForecast()
const windView = computed(() => view.value.wind && windAvailable.value && step.value ? { at: step.value.at, model: view.value.model, height: Math.max(0, timeline.value!.heights.indexOf(view.value.height)) } : null)
const wind = ref<WindMap | null>(null)
const windFailed = ref(false)
const showWind = (map: WindMap | null, failed: boolean) => {
  wind.value = map
  windFailed.value = failed
}

const thermalView = computed(() => view.value.thermal && thermalStep.value
  ? { layer: view.value.thermal, at: thermalStep.value.at, model: thermalStep.value.model, run: thermalStep.value.run, maxZoom: thermals.value!.maxZoom } : null)
const thermalMapFailed = ref(false)
watch(thermalView, () => { thermalMapFailed.value = false })
const { achievementsEnabled } = useAchievements()
const reported = useState('thermalForecastReported', () => false)
/** The first thermal map a member sees earns a trophy; only the browser knows that it was there, so the page reports it. */
const thermalShown = async (shown: boolean) => {
  thermalMapFailed.value = !shown
  if (!shown || reported.value || !achievementsEnabled.value) return
  reported.value = true
  const { error } = await useAPI('/achievements/thermal-forecast', { method: 'POST' })
  if (error.value) reported.value = false
}

const weatherPlace = ref<WeatherPlace | null>(null)
const weather = useTemplateRef<{ $el: HTMLElement }>('weather')
const showWeather = async (place: WeatherPlace) => {
  weatherPlace.value = place
  selection.value = null
  await nextTick()
  weather.value?.$el.scrollIntoView?.({ block: 'start', behavior: 'smooth' })
}
watch(() => view.value.model, loadForecast)
// new runs come every three hours, and hours go by
const RELOAD_MS = 10 * 60 * 1000
let reload: ReturnType<typeof setInterval> | undefined
onMounted(() => {
  loadForecast()
  reload = setInterval(loadForecast, RELOAD_MS)
})
onBeforeUnmount(() => clearInterval(reload))

const dataWarning = computed(() => {
  const aviation = info.value?.aviation
  return !aviation ? null : !aviation.enabled ? 'flightPrep.noAviation' : !aviation.loadedAt ? 'flightPrep.neverLoaded' : aviation.outdated ? 'flightPrep.outdated' : null
})

const goTo = (place: Place) => {
  selection.value = null
  map.value?.goTo(place)
}

const addAirfield = ({ name, elevationMetres, lon, lat }: PlacedAirfield) => {
  placeNext({ name: name.slice(0, 100), lon, lat, elevation: elevationMetres })
  selection.value = null
}

const { data, error } = await useAPI<MapInfo>('/flight-preparation/map', { method: 'GET' })
if (error.value || !data.value) {
  errorMessage.value = t('flightPrep.loadError')
} else {
  info.value = data.value
}
</script>
