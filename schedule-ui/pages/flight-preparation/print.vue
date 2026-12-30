<template>
  <div class="min-h-dvh bg-default text-default">
    <div class="mx-auto max-w-5xl space-y-6 p-4 text-sm print:max-w-none print:p-0" data-print-view>
      <div class="flex flex-wrap items-center gap-2 print:hidden">
        <UButton icon="i-lucide-printer" :label="$t('flightPrep.print.print')" :disabled="!content.legs.length" data-print-button @click="print" />
        <UButton to="/flight-preparation/calculation" color="neutral" variant="outline" icon="i-lucide-arrow-left" :label="$t('flightPrep.sheet.title')" />
        <p class="text-muted">{{ $t('flightPrep.print.hint') }}</p>
        <fieldset class="flex w-full flex-wrap gap-x-4 gap-y-2" data-print-parts>
          <legend class="mb-1 font-medium">{{ $t('flightPrep.print.parts') }}</legend>
          <UCheckbox v-for="part in offered" :key="part" v-model="chosen[part]" :label="$t(`flightPrep.print.part.${part}`)" :data-print-part="part" />
        </fieldset>
      </div>
      <header class="space-y-1">
        <h1 class="text-xl font-bold text-highlighted">{{ $t('flightPrep.print.title') }}<template v-if="plan.name">: {{ plan.name }}</template></h1>
        <p class="text-muted">{{ $t('flightPrep.print.printedAt', { time: formatTimes(printedAt, locale) }) }}</p>
        <p v-if="forecast.departure" data-print-departure>{{ $t('flightPrep.print.departure', { time: formatTimes(forecast.departure, locale) }) }}</p>
        <p class="font-medium">{{ $t('flightPrep.disclaimer') }} <template v-if="info?.aipLink">{{ $t('flightPrep.aipLink') }}: {{ info.aipLink }}</template></p>
      </header>
      <dl v-if="head.length" class="flex flex-wrap gap-x-6 gap-y-1" data-print-head>
        <div v-for="item in head" :key="item.label" class="flex gap-1"><dt class="text-muted">{{ item.label }}:</dt><dd class="font-medium">{{ item.value }}</dd></div>
      </dl>

      <section v-if="shows('map')" class="break-inside-avoid" data-print-map>
        <!-- as large as on the paper, so the numbers of the route stay where they belong -->
        <div v-if="info && given" class="overflow-x-auto print:overflow-visible"><FlightPrepMap still :info="info" :layers="layers" :route="content.points" :planning="false" :wind="null" class="h-[12cm] w-[17cm]" /></div>
        <p v-else-if="info" class="text-muted print:hidden" data-print-no-consent>{{ $t('flightPrep.print.noConsent') }} <ULink to="/flight-preparation" class="underline">{{ $t('flightPrep.title') }}</ULink></p>
      </section>

      <FlightPrepSchedule v-if="shows('schedule')" print />

      <div v-for="(columns, part) in shows('sheet') ? parts : []" :key="part" class="break-inside-avoid overflow-x-auto print:overflow-visible">
        <table class="w-full min-w-xl table-fixed border-collapse print:min-w-0" data-print-table>
          <thead>
            <tr>
              <th class="w-52 border border-accented p-1.5 text-left">{{ $t('flightPrep.print.leg') }}</th>
              <th v-for="index in columns" :key="index" class="border border-accented p-1.5 text-left wrap-anywhere">{{ index + 1 }}: {{ pointLabel(content.points[index], index) }} – {{ pointLabel(content.points[index + 1], index + 1) }}</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in ROWS" :key="row" :class="{ 'font-semibold': MAIN.includes(row) }">
              <th scope="row" class="border border-accented p-1.5 text-left font-normal">{{ $t(`flightPrep.sheet.${row}`) }}</th>
              <td v-for="index in columns" :key="index" class="border border-accented p-1.5 tabular-nums wrap-anywhere" :data-cell="`${row}-${index}`">{{ cell(row, index) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <div v-if="shows('sheet') && forecasts.some(Boolean)" class="space-y-1" data-print-sources>
        <div v-for="(forecast, index) in forecasts" v-show="forecast" :key="index" class="flex gap-2 text-xs text-muted"><span>{{ index + 1 }}:</span><FlightPrepLegForecast :leg="content.legs[index]!" :forecast="forecast" /></div>
        <p class="text-xs text-muted">{{ $t('flightPrep.weather.source') }} Open-Meteo (CC BY 4.0){{ $t('flightPrep.weather.changed') }}</p>
      </div>
      <p v-if="content.legs.length > 1" class="font-semibold" data-print-total>{{ $t('flightPrep.sheet.total', { distance: formatNumber(total.distance, locale, 1, 'km'), duration: total.duration === null ? '–' : formatDuration(total.duration) }) }}</p>
      <div v-for="text in (['weather', 'remarks'] as const)" v-show="content[text]" :key="text">
        <h2 class="font-semibold">{{ $t(`flightPrep.sheet.${text}`) }}</h2>
        <p class="whitespace-pre-wrap wrap-anywhere">{{ content[text] }}</p>
      </div>

      <FlightPrepRouteAirspaces v-if="shows('airspaces')" print :points="content.points" :altitudes="content.legs.map(leg => leg.altitude)" :distances="results.map(leg => leg.distance)" />
      <template v-if="shows('reports')">
        <div v-for="place in stations" :key="place.label" class="space-y-1" data-print-reports>
          <h2 class="font-semibold">{{ place.label }}</h2>
          <FlightPrepAirportReports :lon="place.lon" :lat="place.lat" />
        </div>
      </template>

      <section v-for="index in drawn" :key="index" class="break-inside-avoid space-y-2" :data-print-drawing="index">
        <h2 class="font-semibold">{{ index + 1 }}: {{ pointLabel(content.points[index], index) }} – {{ pointLabel(content.points[index + 1], index + 1) }}</h2>
        <FlightPrepWindTriangle exact class="overflow-x-auto print:overflow-visible" :result="results[index]!" :tas="content.legs[index]!.tas!" :wind-from="effective[index]!.windFrom ?? 0" :wind-speed="effective[index]!.windSpeed! * UNIT_FACTORS.kmhPerKt" />
      </section>
      <!-- tells at once whether the browser printed in the true size -->
      <div v-if="drawn.length" class="space-y-1" data-ruler>
        <div class="h-2 border-x border-b border-inverted" :style="{ width: '5cm' }" />
        <p class="text-xs text-muted">{{ $t('flightPrep.print.ruler') }}</p>
      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import type { MapInfo } from '~/types/flight-preparation'

/**
 * The briefing on paper or as PDF of the browser: map, schedule, the form "Kursberechnung" with four legs side by side,
 * airspaces, METAR and TAF, and the wind triangles in the size of the form. Everything names its source and age.
 */
const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))

definePageMeta({
  layout: false,
  modules: ['FLIGHT_PREPARATION'],
  middleware: ['authenticated']
})

const { plan, content, results, effective, forecast, forecasts, total } = useRoutePlan()
useHead({ title: () => plan.value.name || t('flightPrep.print.title') })
const printedAt = new Date().toISOString()
const print = () => window.print()

const info = ref<MapInfo | null>(null)
const { given } = useMapConsent(info)
const layers = useMapLayers()
const { data } = await useAPI<MapInfo>('/flight-preparation/map', { method: 'GET' })
info.value = data.value ?? null

const PARTS = ['map', 'schedule', 'sheet', 'airspaces', 'reports', 'drawings'] as const
type Part = typeof PARTS[number]
const chosen = reactive<Record<Part, boolean>>({ map: true, schedule: true, sheet: true, airspaces: true, reports: true, drawings: true })
/** What a route without places on the map, without departure or without wind lacks. */
const placed = computed(() => content.value.points.length > 1 && content.value.points.every(hasPosition))
const offered = computed(() => PARTS.filter(part => part === 'sheet' || (part === 'schedule' ? !!forecast.value.departure : part === 'drawings' ? results.value.some(leg => leg.heading !== null) : placed.value)))
const shows = (part: Part) => chosen[part] && offered.value.includes(part)

/** The airports around start and destination, once when they lie close together. */
const NEAR_KM = 30
const stations = computed(() => {
  const all = content.value.points.map((point, index) => ({ ...point, label: `${t('flightPrep.print.reportsAt')} ${pointLabel(point, index)}` })).filter(hasPosition)
  const [first, last] = [all[0], all.at(-1)]
  if (!first || !last) return []
  return first === last || (measureLeg(first, last)?.distance ?? 0) < NEAR_KM ? [first] : [first, last]
})

const PER_TABLE = 4
const ROWS = ['altitude', 'wind', 'course', 'correction', 'heading', 'variation', 'magneticHeading', 'deviation', 'compassHeading', 'distance', 'climb', 'tas', 'groundSpeed', 'duration', 'qnh', 'reverseHeading', 'notes'] as const
type Row = typeof ROWS[number]
const MAIN: readonly Row[] = ['compassHeading', 'groundSpeed', 'duration']

const parts = computed(() => {
  const indexes = content.value.legs.map((_, index) => index)
  return Array.from({ length: Math.ceil(indexes.length / PER_TABLE) }, (_, part) => indexes.slice(part * PER_TABLE, (part + 1) * PER_TABLE))
})
const drawn = computed(() => shows('drawings') ? results.value.flatMap((result, index) => result.heading === null ? [] : [index]) : [])

const head = computed(() => {
  const { type, registration, waterBallast, deviations: _, ...values } = content.value.aircraft
  return [
    { label: t('flightPrep.aircraft.type'), value: type }, { label: t('flightPrep.aircraft.registration'), value: registration }, { label: t('flightPrep.aircraft.waterBallast'), value: waterBallast ? `${waterBallast} l` : null },
    ...AIRCRAFT_FIELDS.map(({ key, limits }) => ({ label: t(`flightPrep.aircraft.${key}`), value: values[key] === null ? null : [values[key]!.toLocaleString(locale.value), 'unit' in limits ? limits.unit : ''].join(' ').trim() }))
  ].filter(item => item.value)
})

const cell = (row: Row, index: number): string => {
  const [leg, result] = [effective.value[index]!, results.value[index]!]
  const speeds = (kmh: number | null) => kmh === null ? '–' : `${formatNumber(kmh, locale.value)} km/h / ${formatNumber(kmh / UNIT_FACTORS.kmhPerKt, locale.value)} kt`
  switch (row) {
    case 'altitude': return formatNumber(leg.altitude, locale.value, 0, 'm')
    case 'wind': return leg.windSpeed === null ? '–' : `${leg.windFrom === null ? '–' : formatCourse(leg.windFrom)} / ${leg.windSpeed.toLocaleString(locale.value, { maximumFractionDigits: 1 })} kt`
    case 'correction': case 'variation': case 'deviation': return result[row] === null ? '–' : formatAngle(result[row], locale.value)
    case 'course': case 'heading': case 'magneticHeading': case 'compassHeading': case 'reverseHeading':
      return result.impossible && row !== 'course' ? t('flightPrep.sheet.impossible') : result[row] === null ? '–' : formatCourse(result[row])
    case 'distance': return formatNumber(result.distance, locale.value, 1, 'km')
    case 'climb': return leg.climb === null ? '–' : `${leg.climb.toLocaleString(locale.value)} m/s`
    case 'tas': return speeds(leg.tas)
    case 'groundSpeed': return speeds(result.groundSpeed)
    case 'duration': return result.duration === null ? '–' : formatDuration(result.duration)
    case 'qnh': return formatNumber(leg.qnh, 'en', 0, 'hPa').replace(',', '')
    case 'notes': return leg.notes ?? ''
  }
}
</script>
