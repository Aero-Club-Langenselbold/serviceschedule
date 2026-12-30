<template>
  <div class="min-h-dvh bg-default text-default">
    <div class="mx-auto max-w-5xl space-y-6 p-4 text-sm print:max-w-none print:p-0" data-print-view>
      <div class="flex flex-wrap items-center gap-2 print:hidden">
        <UButton icon="i-lucide-printer" :label="$t('flightPrep.sheet.print')" :disabled="!content.legs.length" data-print-button @click="print" />
        <UButton to="/flight-preparation/calculation" color="neutral" variant="outline" icon="i-lucide-arrow-left" :label="$t('flightPrep.sheet.title')" />
        <p class="text-muted">{{ $t('flightPrep.print.hint') }}</p>
      </div>
      <header class="space-y-1">
        <h1 class="text-xl font-bold text-highlighted">{{ $t('flightPrep.sheet.title') }}<template v-if="plan.name">: {{ plan.name }}</template></h1>
        <p class="text-muted">{{ $t('flightPrep.print.printedAt', { time: formatTimes(printedAt, locale) }) }}</p>
        <p class="font-medium">{{ $t('flightPrep.disclaimer') }}</p>
      </header>
      <dl v-if="head.length" class="flex flex-wrap gap-x-6 gap-y-1" data-print-head>
        <div v-for="item in head" :key="item.label" class="flex gap-1"><dt class="text-muted">{{ item.label }}:</dt><dd class="font-medium">{{ item.value }}</dd></div>
      </dl>

      <table v-for="(columns, part) in parts" :key="part" class="w-full table-fixed border-collapse break-inside-avoid" data-print-table>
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
      <div v-if="forecasts.some(Boolean)" class="space-y-1" data-print-sources>
        <div v-for="(forecast, index) in forecasts" v-show="forecast" :key="index" class="flex gap-2 text-xs text-muted"><span>{{ index + 1 }}:</span><FlightPrepLegForecast :leg="content.legs[index]!" :forecast="forecast" /></div>
        <p class="text-xs text-muted">{{ $t('flightPrep.weather.source') }} Open-Meteo (CC BY 4.0){{ $t('flightPrep.weather.changed') }}</p>
      </div>
      <p v-if="content.legs.length > 1" class="font-semibold" data-print-total>{{ $t('flightPrep.sheet.total', { distance: formatNumber(total.distance, locale, 1, 'km'), duration: total.duration === null ? '–' : formatDuration(total.duration) }) }}</p>
      <div v-for="text in (['weather', 'remarks'] as const)" v-show="content[text]" :key="text">
        <h2 class="font-semibold">{{ $t(`flightPrep.sheet.${text}`) }}</h2>
        <p class="whitespace-pre-wrap wrap-anywhere">{{ content[text] }}</p>
      </div>

      <section v-for="index in drawn" :key="index" class="break-inside-avoid space-y-2" :data-print-drawing="index">
        <h2 class="font-semibold">{{ index + 1 }}: {{ pointLabel(content.points[index], index) }} – {{ pointLabel(content.points[index + 1], index + 1) }}</h2>
        <FlightPrepWindTriangle exact :result="results[index]!" :tas="content.legs[index]!.tas!" :wind-from="effective[index]!.windFrom ?? 0" :wind-speed="effective[index]!.windSpeed! * UNIT_FACTORS.kmhPerKt" />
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
/** The form "Kursberechnung" on paper: four legs side by side, then the wind triangles in the size of the form. */
const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))

definePageMeta({
  layout: false,
  modules: ['FLIGHT_PREPARATION'],
  middleware: ['authenticated']
})

const { plan, content, results, effective, forecasts, total } = useRoutePlan()
useHead({ title: () => plan.value.name || t('flightPrep.sheet.title') })
const printedAt = new Date().toISOString()
const print = () => window.print()

const PER_TABLE = 4
const ROWS = ['altitude', 'wind', 'course', 'correction', 'heading', 'variation', 'magneticHeading', 'deviation', 'compassHeading', 'distance', 'climb', 'tas', 'groundSpeed', 'duration', 'qnh', 'reverseHeading', 'notes'] as const
type Row = typeof ROWS[number]
const MAIN: readonly Row[] = ['compassHeading', 'groundSpeed', 'duration']

const parts = computed(() => {
  const indexes = content.value.legs.map((_, index) => index)
  return Array.from({ length: Math.ceil(indexes.length / PER_TABLE) }, (_, part) => indexes.slice(part * PER_TABLE, (part + 1) * PER_TABLE))
})
const drawn = computed(() => results.value.flatMap((result, index) => result.heading === null ? [] : [index]))

const head = computed(() => {
  const { type, registration, deviations: _, ...values } = content.value.aircraft
  return [
    { label: t('flightPrep.aircraft.type'), value: type }, { label: t('flightPrep.aircraft.registration'), value: registration },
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
