<template>
  <section class="flex flex-col overflow-hidden rounded-xl border border-default bg-default shadow-lg" :aria-label="$t('flightPrep.selection.title')" data-map-selection>
    <header class="flex items-center justify-between gap-2 border-b border-default px-4 py-2">
      <h2 class="font-semibold text-highlighted">{{ $t('flightPrep.selection.title') }}</h2>
      <UButton color="neutral" variant="ghost" icon="i-lucide-x" :aria-label="$t('common.close')" data-close-selection @click="emit('close')" />
    </header>
    <div class="space-y-4 overflow-y-auto p-4 text-sm">
      <UButton v-if="weather" size="sm" color="neutral" variant="outline" icon="i-lucide-cloud-sun" :label="$t('flightPrep.weather.show')" data-show-weather @click="showWeather" />
      <article v-for="airfield in selection.airfields" :key="airfield.id" class="space-y-1" :data-airfield="airfield.id">
        <h3 class="font-medium text-highlighted">{{ airfield.name }}<template v-if="airfield.icao"> ({{ airfield.icao }})</template></h3>
        <p class="text-muted">{{ $t(`flightPrep.airfieldTypes.${airfield.type}`) }}</p>
        <p v-if="airfield.elevationMetres !== null">{{ $t('flightPrep.selection.elevation', { height: formatHeight(airfield.elevationMetres, locale) }) }}</p>
        <p v-if="airfield.frequency">{{ $t('flightPrep.selection.frequency', { frequency: airfield.frequency }) }}</p>
        <p v-for="runway in airfield.runways" :key="runway.designators">
          {{ $t('flightPrep.selection.runway', { designators: runway.designators }) }}: {{ [runway.lengthMetres ? `${runway.lengthMetres.toLocaleString(locale)} m` : null, $t(`flightPrep.surfaces.${runway.surface}`)].filter(Boolean).join(', ') }}
        </p>
        <p v-if="airfield.ppr">{{ $t('flightPrep.selection.ppr') }}</p>
        <p v-if="airfield.winchOnly">{{ $t('flightPrep.selection.winchOnly') }}</p>
        <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-route" :label="$t('flightPrep.selection.addToRoute')" data-add-to-route @click="emit('airfield', airfield)" />
      </article>
      <article v-for="point in selection.reportingPoints" :key="point.id" class="space-y-1" :data-reporting-point="point.id">
        <h3 class="font-medium text-highlighted">{{ point.name }}</h3>
        <p class="text-muted">{{ $t(point.compulsory ? 'flightPrep.selection.compulsory' : 'flightPrep.selection.onRequestPoint') }}<template v-if="point.airfields"> · {{ point.airfields }}</template></p>
      </article>
      <template v-if="selection.airspaces.length">
        <h3 class="font-medium text-highlighted">{{ $t('flightPrep.selection.airspaces', { count: selection.airspaces.length }, selection.airspaces.length) }}</h3>
        <ul class="space-y-3">
          <li v-for="airspace in selection.airspaces" :key="airspace.id" class="border-l-4 pl-3" :style="{ borderColor: `var(${AIRSPACE_COLORS[airspace.group]})` }" :data-airspace="airspace.id">
            <p class="font-medium text-highlighted wrap-anywhere">{{ airspace.name }}</p>
            <p class="text-muted">
              {{ $t(`flightPrep.types.${airspace.type}`) }} · {{ airspace.airspaceClass.length === 1 ? $t('flightPrep.selection.airspaceClass', { name: airspace.airspaceClass }) : $t('flightPrep.selection.noClass') }}
            </p>
            <dl class="mt-1 grid grid-cols-[auto_1fr] gap-x-3 tabular-nums">
              <template v-for="side in (['upper', 'lower'] as const)" :key="side">
                <dt class="text-muted">{{ $t(`flightPrep.selection.${side}`) }}</dt>
                <dd :data-limit="side">{{ formatLimit(airspace[side]) }} <span v-if="limitInMetres(airspace[side], locale)" class="text-muted">{{ limitInMetres(airspace[side], locale) }}</span></dd>
              </template>
            </dl>
            <p v-if="airspace.frequency">{{ $t('flightPrep.selection.frequency', { frequency: airspace.frequency }) }}</p>
            <p v-if="airspace.byNotam || airspace.onDemand || airspace.onRequest" class="text-muted">
              {{ $t(airspace.byNotam ? 'flightPrep.selection.byNotam' : airspace.onDemand ? 'flightPrep.selection.onDemand' : 'flightPrep.selection.onRequest') }}
            </p>
          </li>
        </ul>
      </template>
      <p v-if="nothing" class="text-muted" data-nothing-here>{{ $t('flightPrep.selection.nothing') }}</p>
      <p v-else class="text-xs text-muted">{{ $t('flightPrep.selection.legend') }}</p>
    </div>
  </section>
</template>

<script lang="ts" setup>
import type { MapSelection, PlacedAirfield, WeatherPlace } from '~/types/flight-preparation'

/** What lies where the map was touched: airfields, reporting points and every shown airspace from the lowest one up. `weather`: whether there is a forecast. */
const props = defineProps<{ selection: MapSelection, weather?: boolean }>()
const emit = defineEmits<{ close: [], airfield: [airfield: PlacedAirfield], weather: [place: WeatherPlace] }>()

/** Of the airfield that was touched, else of the place itself. */
const showWeather = () => {
  const [airfield] = props.selection.airfields
  const { lon, lat } = airfield ?? props.selection
  emit('weather', { lon, lat, name: airfield?.name ?? null })
}

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const nothing = computed(() => !props.selection.airspaces.length && !props.selection.airfields.length && !props.selection.reportingPoints.length)
</script>
