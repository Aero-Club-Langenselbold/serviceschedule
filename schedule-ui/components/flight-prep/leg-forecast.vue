<template>
  <div v-if="forecast" class="space-y-0.5 text-xs text-muted" data-leg-forecast>
    <p v-if="wind && forecast.run" data-leg-wind-source>
      {{ $t('flightPrep.routeWeather.windFrom', { wind: formatWind(forecast.wind), model: MODEL_NAMES[forecast.run.model], run: forecast.run.run ? formatTimes(forecast.run.run, locale) : '?', time: formatTimes(forecast.at!, locale) }) }}<template v-if="forecast.run.loadedAt">{{ ' ' }}{{ $t('flightPrep.weather.loaded', { time: formatTimes(forecast.run.loadedAt, locale) }) }}</template>
      <UBadge v-if="forecast.run.outdated" color="error" variant="subtle" size="sm" :label="$t('flightPrep.weather.outdated')" />
    </p>
    <p v-else-if="forecast.wind" data-leg-wind-replaced>{{ $t('flightPrep.routeWeather.replaced', { wind: formatWind(forecast.wind) }) }}</p>
    <p v-else-if="forecast.reason" class="text-warning" data-leg-no-wind>{{ $t(`flightPrep.routeWeather.reasons.${forecast.reason}`) }}</p>
    <p v-if="qnh && forecast.qnh" data-leg-qnh-source>{{ $t('flightPrep.routeWeather.qnhFrom', { qnh: forecast.qnh.value, airport: forecast.qnh.airport, time: formatTimes(forecast.qnh.observedAt, locale) }) }}</p>
  </div>
</template>

<script lang="ts" setup>
import type { Leg, LegForecast } from '~/types/flight-preparation'

/** Where wind and QNH of a leg come from while they are not entered. */
const props = defineProps<{ leg: Leg, forecast: LegForecast | null }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const wind = computed(() => !!props.forecast?.wind && props.leg.windFrom === null && props.leg.windSpeed === null)
const qnh = computed(() => props.leg.qnh === null)
</script>
