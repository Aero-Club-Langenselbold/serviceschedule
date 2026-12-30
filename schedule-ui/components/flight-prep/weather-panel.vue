<template>
  <section class="space-y-5 rounded-xl border border-default bg-default p-4" :aria-label="title" data-weather-panel>
    <header class="flex items-start justify-between gap-2">
      <div>
        <h2 class="flex items-center gap-1 text-lg font-semibold text-highlighted">{{ title }} <HelpButton topic="operations/flight-weather#place" /></h2>
        <p class="text-sm text-muted tabular-nums">{{ formatPosition(place, locale) }}<template v-if="forecast?.elevation != null"> · {{ $t('flightPrep.weather.elevation', { height: formatHeight(forecast.elevation, locale) }) }}</template></p>
      </div>
      <UButton color="neutral" variant="ghost" icon="i-lucide-x" :aria-label="$t('common.close')" data-close-weather @click="emit('close')" />
    </header>
    <p v-if="failed" class="text-sm text-error" role="alert" data-weather-failed>{{ $t('flightPrep.weather.loadError') }}</p>
    <p v-else-if="!forecast" class="text-sm text-muted" role="status">{{ $t('flightPrep.weather.loading') }}</p>
    <template v-else>
      <template v-if="hour">
        <div class="space-y-2">
          <h3 class="font-semibold text-highlighted" data-weather-hour>{{ $t('flightPrep.weather.valid', { time: formatTimes(hour.at, locale), model: MODEL_NAMES[hour.model] }) }}</h3>
          <dl class="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
            <div v-for="item in facts" :key="item.key" class="rounded-lg bg-elevated p-3" :data-fact="item.key"><dt class="text-muted">{{ $t(`flightPrep.weather.${item.key}`) }}</dt><dd class="text-base font-semibold text-highlighted tabular-nums">{{ item.value }}</dd></div>
          </dl>
          <p class="text-xs text-muted">{{ $t('flightPrep.weather.baseHint') }}</p>
        </div>
        <div class="space-y-2">
          <h3 class="font-semibold text-highlighted">{{ $t('flightPrep.weather.profile') }}</h3>
          <FlightPrepTemperatureProfile :levels="hour.profile" />
        </div>
        <div class="space-y-2">
          <h3 class="font-semibold text-highlighted">{{ $t('flightPrep.weather.course', { day: formatForecastDay(hour.at, locale) }) }}</h3>
          <div class="overflow-x-auto">
            <table class="w-full min-w-160 text-sm tabular-nums" data-day-course>
              <thead><tr class="border-b border-default text-left text-muted"><th v-for="column in COLUMNS" :key="column" class="py-1 pr-3 font-medium">{{ $t(`flightPrep.weather.${column}`) }}</th></tr></thead>
              <tbody>
                <tr v-for="row in day" :key="row.at" class="border-b border-default" :class="{ 'bg-primary/10 font-medium': row.at === hour.at }" :data-hour="row.at">
                  <td class="py-1 pr-3"><button type="button" class="cursor-pointer underline" :aria-pressed="row.at === hour.at" @click="at = row.at">{{ formatHour(row.at, locale) }}</button></td>
                  <td class="py-1 pr-3">{{ degree(row.temperature) }}</td>
                  <td class="py-1 pr-3">{{ degree(row.dewPoint) }}</td>
                  <td class="py-1 pr-3">{{ base(row) }}</td>
                  <td class="py-1 pr-3 whitespace-nowrap">{{ formatWind(row.wind) }}</td>
                  <td class="py-1 pr-3">{{ formatNumber(row.gusts, locale, 0, 'kt') }}</td>
                  <td class="py-1 pr-3 whitespace-nowrap">{{ [row.lowClouds, row.midClouds, row.highClouds].map(value => formatNumber(value, locale)).join(' / ') }} %</td>
                  <td class="py-1 pr-3">{{ formatNumber(row.precipitation, locale, 1, 'mm') }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </template>
      <p v-else-if="!forecast.problem" class="text-sm text-muted" data-no-forecast>{{ $t('flightPrep.weather.noForecast') }}</p>
      <FlightPrepWeatherSource :runs="forecast.runs" :problem="forecast.problem" />
    </template>
    <FlightPrepThermalPlace v-if="thermalsAvailable" :lon="place.lon" :lat="place.lat" class="border-t border-default pt-4" />
    <FlightPrepAirportReports :lon="place.lon" :lat="place.lat" class="border-t border-default pt-4" />
  </section>
</template>

<script lang="ts" setup>
import type { PointForecast, PointHour, WeatherPlace } from '~/types/flight-preparation'

/** The weather at a place of the map: the hour chosen in the timeline, its day and the airports around. */
const props = defineProps<{ place: WeatherPlace }>()
const emit = defineEmits<{ close: [] }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { at, view, thermalsAvailable } = useForecast()

const COLUMNS = ['time', 'temperature', 'dewPoint', 'cloudBase', 'wind', 'gusts', 'cloudLayers', 'precipitation'] as const
const title = computed(() => props.place.name ? t('flightPrep.weather.at', { name: props.place.name }) : t('flightPrep.weather.here'))

const forecast = ref<PointForecast | null>(null)
const failed = ref(false)
watch(() => [props.place.lon, props.place.lat, view.value.model] as const, async (asked) => {
  forecast.value = null
  failed.value = false
  const [lon, lat, model] = asked
  const { data, error } = await useAPI<PointForecast>('/flight-preparation/forecast/point', { method: 'GET', query: { lon, lat, model } })
  // another place meanwhile
  if (lon !== props.place.lon || lat !== props.place.lat || model !== view.value.model) return
  failed.value = !!error.value || !data.value
  forecast.value = data.value ?? null
}, { immediate: true })

/** Late in the forecast the model only has every third hour, the thermal maps the ones between as well: then the nearest, under its own time. */
const NEAR = 90 * 60_000
const hour = computed(() => {
  if (!at.value) return null
  const distance = (other: PointHour) => Math.abs(Date.parse(other.at) - Date.parse(at.value!))
  const nearest = (forecast.value?.hours ?? []).reduce<PointHour | null>((best, other) => best && distance(best) <= distance(other) ? best : other, null)
  return nearest && distance(nearest) <= NEAR ? nearest : null
})
const day = computed(() => hour.value ? forecast.value!.hours.filter(other => forecastDay(other.at) === forecastDay(hour.value!.at)) : [])

const degree = (value: number | null) => formatNumber(value, locale.value, 1, '°C')
const base = ({ cloudBase }: PointHour) => cloudBase === null ? '–' : t('flightPrep.weather.aboveGround', { height: cloudBase.toLocaleString(locale.value) })
const facts = computed(() => hour.value && [
  { key: 'temperature', value: degree(hour.value.temperature) },
  { key: 'dewPoint', value: degree(hour.value.dewPoint) },
  { key: 'cloudBase', value: base(hour.value) },
  { key: 'groundWind', value: formatWind(hour.value.wind) }
])
</script>
