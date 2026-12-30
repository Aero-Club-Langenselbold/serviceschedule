<template>
  <section class="space-y-3 rounded-xl border border-default bg-default p-4" data-route-forecast>
    <h2 class="flex items-center gap-1 font-semibold text-highlighted">{{ $t('flightPrep.routeWeather.title') }} <HelpButton topic="operations/flight-weather#route" /></h2>
    <p class="text-sm text-muted">{{ $t('flightPrep.routeWeather.hint') }}</p>
    <div class="flex flex-wrap items-end gap-3">
      <UFormField :label="$t('flightPrep.routeWeather.day')"><USelect :model-value="day" :items="days" class="w-44" data-departure-day @update:model-value="chooseDay" /></UFormField>
      <UFormField :label="$t('flightPrep.routeWeather.time')"><USelect :model-value="forecast.departure ?? undefined" :items="hours" :disabled="!forecast.departure" class="w-28" data-departure-time @update:model-value="value => forecast.departure = String(value)" /></UFormField>
      <UFormField :label="$t('flightPrep.weather.model')"><USelect v-model="forecast.model" :items="models" class="w-64" data-route-model /></UFormField>
    </div>
    <template v-if="forecast.departure">
      <p v-if="failed" class="text-sm text-error" role="alert" data-route-forecast-failed>{{ $t('flightPrep.weather.loadError') }}</p>
      <p v-else-if="loading" class="text-sm text-muted" role="status">{{ $t('flightPrep.weather.loading') }}</p>
      <p v-if="noPlaces" class="text-sm text-muted" data-route-without-places>{{ $t('flightPrep.routeWeather.noPlaces') }}</p>
      <FlightPrepWeatherSource :runs="runs" :problem="problem" />
    </template>
    <p v-else-if="timeline?.problem === 'OFF'" class="text-sm text-muted" data-route-weather-off>{{ $t('flightPrep.weather.off') }}</p>
  </section>
</template>

<script lang="ts" setup>
import type { LegForecast, ModelChoice, NearbyReports, RouteWind, RunInfo, Timeline, WeatherProblem } from '~/types/flight-preparation'

/**
 * Fills wind and QNH of the legs from forecast and METAR once the member chose a departure. The values stay beside what is
 * entered (useRoutePlan#effective) and are neither part of the route nor stored with it.
 */
const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { content, forecast, legTimes, forecastKeys, forecasts } = useRoutePlan()

/** A METAR says nothing about later. */
const METAR_HOURS = 2
const NONE = 'none'

const timeline = ref<Timeline | null>(null)
const loadTimeline = async () => {
  const { data } = await useAPI<Timeline>('/flight-preparation/forecast', { method: 'GET', query: { model: forecast.value.model } })
  timeline.value = data.value ?? null
}
watch(() => forecast.value.model, loadTimeline, { immediate: true })

const steps = computed(() => timeline.value?.steps.map(step => step.at) ?? [])
const models = computed(() => MODEL_CHOICES.map((value: ModelChoice) => ({ value, label: value === 'AUTO' ? t('flightPrep.weather.auto') : MODEL_NAMES[value] })))
const days = computed(() => {
  // the chosen one stays in the list even when the timeline could not be loaded
  const all = [...steps.value, ...(forecast.value.departure ? [forecast.value.departure] : [])].sort()
  return [{ value: NONE, label: t('flightPrep.routeWeather.none') }, ...new Map(all.map(at => [forecastDay(at), { value: forecastDay(at), label: formatForecastDay(at, locale.value) }])).values()]
})
const day = computed(() => forecast.value.departure ? forecastDay(forecast.value.departure) : NONE)
const hours = computed(() => [...new Set([...steps.value, ...(forecast.value.departure ? [forecast.value.departure] : [])])].sort()
  .filter(at => forecastDay(at) === day.value).map(at => ({ value: at, label: formatHour(at, locale.value) })))
/** The same time as before, at first noon: about when gliders take off. */
const chooseDay = (value: unknown) => {
  const former = forecast.value.departure ? new Date(forecast.value.departure).getHours() : 12
  const found = steps.value.filter(at => forecastDay(at) === value)
  forecast.value.departure = found.length ? found.reduce((best, at) => Math.abs(new Date(at).getHours() - former) < Math.abs(new Date(best).getHours() - former) ? at : best) : null
}

const loading = ref(false)
const failed = ref(false)
const problem = ref<WeatherProblem | null>(null)
const noPlaces = computed(() => !content.value.points.slice(1).some((to, index) => hasPosition(to) && hasPosition(content.value.points[index]!)))
const runs = computed(() => {
  const found = new Map<string, RunInfo>()
  forecasts.value.forEach(leg => { if (leg?.run) found.set(leg.run.model, leg.run) })
  return [...found.values()]
})

/** The newest pressure an airport near the start of a leg reports, only for a flight right now. */
const qnhAt = async (place: { lon: number, lat: number }, time: string): Promise<LegForecast['qnh']> => {
  if (Math.abs(Date.parse(time) - Date.now()) > METAR_HOURS * 3_600_000) return null
  const { data } = await useAPI<NearbyReports>('/flight-preparation/airport-weather', { method: 'GET', query: { lon: place.lon, lat: place.lat } })
  const airport = data.value?.airports.find(({ metar }) => metar && !metar.outdated && metar.qnh !== null)
  return airport ? { value: airport.metar!.qnh!, airport: airport.icao, observedAt: airport.metar!.observedAt } : null
}

const request = computed(() => forecast.value.departure ? JSON.stringify(forecastKeys.value) : '')
let timer: ReturnType<typeof setTimeout> | undefined
const ask = async () => {
  const asked = request.value
  const { points, legs } = content.value
  const placed = legs.flatMap((leg, index) => {
    const [from, to] = [points[index]!, points[index + 1]!]
    return hasPosition(from) && hasPosition(to) ? [{ index, from: { lon: from.lon, lat: from.lat }, to: { lon: to.lon, lat: to.lat }, altitude: leg.altitude, at: legTimes.value[index]! }] : []
  })
  const keys = [...forecastKeys.value]
  if (!placed.length) {
    loading.value = false
    return
  }
  const [{ data, error }, qnhs] = await Promise.all([
    useAPI<RouteWind>('/flight-preparation/forecast/route', { method: 'POST', body: { model: forecast.value.model, legs: placed.map(({ index: _, ...leg }) => leg) } }),
    Promise.all(placed.map(leg => qnhAt(leg.from, leg.at)))
  ])
  // changed meanwhile
  if (asked !== request.value) return
  loading.value = false
  failed.value = !!error.value || !data.value
  problem.value = data.value?.problem ?? null
  const found: (LegForecast | null)[] = legs.map(() => null)
  placed.forEach(({ index }, position) => {
    const leg = data.value?.legs[position]
    const run = leg?.wind ? data.value!.runs.find(({ model }) => model === leg.model) ?? null : null
    found[index] = { key: keys[index]!, wind: leg?.wind ?? null, reason: leg?.reason ?? null, run, at: leg?.at ?? null, qnh: qnhs[position]! }
  })
  // without an answer the former values stay, they name their run
  if (!failed.value) forecast.value.legs = found
}
watch(request, (value) => {
  clearTimeout(timer)
  failed.value = false
  problem.value = null
  loading.value = !!value
  if (value) timer = setTimeout(ask, 500)
}, { immediate: true })
onBeforeUnmount(() => clearTimeout(timer))
</script>
