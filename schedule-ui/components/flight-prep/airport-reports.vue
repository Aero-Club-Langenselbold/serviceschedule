<template>
  <section class="space-y-3" data-airport-reports>
    <h3 class="font-semibold text-highlighted">{{ $t('flightPrep.weather.airports') }}</h3>
    <p v-if="failed" class="text-sm text-error" role="alert">{{ $t('flightPrep.weather.loadError') }}</p>
    <p v-else-if="!reports" class="text-sm text-muted" role="status">{{ $t('flightPrep.weather.loading') }}</p>
    <template v-else>
      <p v-if="reports.problem" class="text-sm" :class="reports.problem === 'OFF' ? 'text-muted' : 'text-error'" data-reports-problem>{{ $t(reports.problem === 'OFF' ? 'flightPrep.weather.off' : `flightPrep.weather.problems.${reports.problem}`) }}</p>
      <p v-else-if="!reports.airports.length" class="text-sm text-muted" data-no-reports>{{ $t('flightPrep.weather.noReports') }}</p>
      <article v-for="airport in reports.airports" :key="airport.icao" class="space-y-1 text-sm" :data-airport="airport.icao">
        <h4 class="font-medium text-highlighted">{{ airport.icao }} · {{ airport.name }} <span class="font-normal text-muted">({{ $t('flightPrep.weather.distance', { distance: airport.distanceKm }) }})</span></h4>
        <template v-if="airport.metar">
          <p class="font-mono text-xs wrap-anywhere" data-metar>{{ airport.metar.report }}</p>
          <p class="text-xs text-muted">
            {{ $t('flightPrep.weather.observed', { time: formatTimes(airport.metar.observedAt, locale) }) }}<template v-if="airport.metar.qnh !== null"> · QNH {{ airport.metar.qnh }} hPa</template>
            <UBadge v-if="airport.metar.outdated" color="error" variant="subtle" size="sm" :label="$t('flightPrep.weather.outdated')" data-metar-outdated />
          </p>
        </template>
        <template v-if="airport.taf">
          <p class="font-mono text-xs wrap-anywhere" data-taf>{{ airport.taf.report }}</p>
          <p class="text-xs text-muted">{{ $t('flightPrep.weather.tafUntil', { time: formatTimes(airport.taf.validUntil, locale) }) }}</p>
        </template>
      </article>
      <p v-if="reports.loadedAt" class="text-xs text-muted" data-reports-source>
        {{ $t('flightPrep.weather.reportsLoaded', { time: formatTimes(reports.loadedAt, locale) }) }}
        <ULink to="https://aviationweather.gov/" target="_blank" rel="noopener noreferrer" class="underline">Aviation Weather Center (NOAA)</ULink>
      </p>
    </template>
  </section>
</template>

<script lang="ts" setup>
import type { NearbyReports } from '~/types/flight-preparation'

/** METAR and TAF of the airports around a place, as they are published. */
const props = defineProps<{ lon: number, lat: number }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const reports = ref<NearbyReports | null>(null)
const failed = ref(false)

watch(() => [props.lon, props.lat], async ([lon, lat]) => {
  reports.value = null
  failed.value = false
  const { data, error } = await useAPI<NearbyReports>('/flight-preparation/airport-weather', { method: 'GET', query: { lon: lon!, lat: lat! } })
  if (lon !== props.lon || lat !== props.lat) return
  failed.value = !!error.value || !data.value
  reports.value = data.value ?? null
}, { immediate: true })
</script>
