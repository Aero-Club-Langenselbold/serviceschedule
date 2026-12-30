<template>
  <section class="space-y-4 rounded-xl border border-default bg-default p-4" :data-leg="index">
    <header class="flex flex-wrap items-center justify-between gap-2">
      <h2 class="font-semibold text-highlighted">{{ $t('flightPrep.sheet.leg', { number: index + 1 }) }}</h2>
      <UButton v-if="several" size="sm" color="neutral" variant="ghost" icon="i-lucide-copy-check" :label="$t('flightPrep.sheet.applyToAll')" data-apply-to-all @click="emit('applyToAll')" />
    </header>

    <div class="grid gap-3 sm:grid-cols-2">
      <UFormField :label="$t('flightPrep.sheet.from')"><UInput v-model="from.name" maxlength="100" class="w-full" :placeholder="`WP ${index + 1}`" data-from /></UFormField>
      <UFormField :label="$t('flightPrep.sheet.to')"><UInput v-model="to.name" maxlength="100" class="w-full" :placeholder="`WP ${index + 2}`" data-to /></UFormField>
    </div>
    <div class="grid grid-cols-2 gap-3 sm:grid-cols-3">
      <FlightPrepNumberField v-for="field in FIELDS" :key="field.key" v-model="leg[field.key]" v-bind="field.limits" :label="$t(`flightPrep.sheet.${field.key}`)" :help="helpOf(field.key)" :placeholder="placeholderOf(field.key)" :data-field="field.key" @update:model-value="emit('edited')" />
    </div>

    <FlightPrepLegForecast :leg="leg" :forecast="forecast" />

    <UAlert v-if="result.impossible" color="error" variant="subtle" icon="i-lucide-circle-x" :title="$t('flightPrep.sheet.impossible')" :description="$t('flightPrep.sheet.impossibleHint')" data-impossible />
    <template v-else>
      <dl class="grid grid-cols-[1fr_auto] gap-x-4 gap-y-1 rounded-lg bg-elevated p-3 text-sm tabular-nums" data-results>
        <template v-for="row in rows" :key="row.key">
          <dt class="text-muted">{{ $t(`flightPrep.sheet.${row.key}`) }}</dt>
          <dd class="text-right" :class="row.main ? 'text-base font-semibold text-highlighted' : 'text-default'" :data-result="row.key">{{ row.value }}</dd>
        </template>
      </dl>
      <p v-if="missing" class="text-sm text-muted" data-missing>{{ missing }}</p>
      <UAlert v-if="result.duration !== null && result.duration > LONG_LEG_MINUTES" color="warning" variant="subtle" icon="i-lucide-clock-alert" :description="$t('flightPrep.sheet.longLeg')" data-long-leg />
      <FlightPrepWindTriangle v-if="result.heading !== null" :result="result" :tas="leg.tas!" :wind-from="effective.windFrom ?? 0" :wind-speed="effective.windSpeed! * UNIT_FACTORS.kmhPerKt" />
    </template>

    <UFormField :label="$t('flightPrep.sheet.notes')" :help="$t('flightPrep.sheet.notesHint')">
      <UTextarea :model-value="leg.notes ?? ''" :rows="2" autoresize maxlength="500" class="w-full" data-notes @update:model-value="value => leg.notes = String(value) || null" />
    </UFormField>
  </section>
</template>

<script lang="ts" setup>
import type { LegMeasure, LegResult } from '~/composables/useNavigation'
import type { Leg, LegForecast, RoutePoint } from '~/types/flight-preparation'

/** One column of the form "Kursberechnung": what is entered, and what is calculated from it. `effective`: with the forecast where nothing is entered. */
const leg = defineModel<Leg>({ required: true })
const props = defineProps<{ index: number, from: RoutePoint, to: RoutePoint, measured: LegMeasure | null, result: LegResult, effective: Leg, forecast: LegForecast | null, several: boolean }>()
const emit = defineEmits<{ edited: [], applyToAll: [] }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))

type Field = 'altitude' | 'windFrom' | 'windSpeed' | 'course' | 'distance' | 'tas' | 'variation' | 'deviation' | 'climb' | 'qnh'
const FIELDS: { key: Field, limits: { max: number, min?: number, unit: string, whole?: boolean } }[] = [
  { key: 'altitude', limits: { max: 15000, unit: 'm', whole: true } },
  { key: 'windFrom', limits: { max: 360, unit: '°' } },
  { key: 'windSpeed', limits: { max: 300, unit: 'kt' } },
  { key: 'course', limits: { max: 360, unit: '°' } },
  { key: 'distance', limits: { max: 5000, unit: 'km' } },
  { key: 'tas', limits: { max: 600, unit: 'km/h' } },
  { key: 'variation', limits: { min: -180, max: 180, unit: '°' } },
  { key: 'deviation', limits: { min: -180, max: 180, unit: '°' } },
  { key: 'climb', limits: { max: 30, unit: 'm/s' } },
  { key: 'qnh', limits: { min: 800, max: 1100, unit: 'hPa', whole: true } }
]

/** What applies while the field is empty. */
const placeholderOf = (key: Field) => {
  const value = leg.value[key] === null && (key === 'windFrom' || key === 'windSpeed' || key === 'qnh') ? props.effective[key] : key === 'course' ? props.measured?.course : key === 'distance' ? props.measured?.distance : key === 'variation' ? props.measured?.variation : key === 'deviation' && leg.value.deviation === null ? props.result.deviation : null
  return value === null || value === undefined ? undefined : value.toLocaleString(locale.value, { maximumFractionDigits: 1, useGrouping: key !== 'qnh' })
}
const helpOf = (key: Field) => {
  if (key === 'windSpeed' && props.effective.windSpeed) return `= ${formatNumber(props.effective.windSpeed * UNIT_FACTORS.kmhPerKt, locale.value, 1, 'km/h')}`
  if (key === 'tas' && leg.value.tas) return `= ${formatNumber(leg.value.tas / UNIT_FACTORS.kmhPerKt, locale.value, 1, 'kt')}`
  return undefined
}

const missing = computed(() => {
  if (props.result.groundSpeed === null) {
    const names = [
      props.result.course === null ? 'course' : null, props.effective.windSpeed === null ? 'windSpeed' : null,
      props.effective.windFrom === null && props.effective.windSpeed !== 0 ? 'windFrom' : null, !leg.value.tas ? 'tas' : null
    ].filter(key => key !== null)
    return t('flightPrep.sheet.missing', { fields: names.map(key => t(`flightPrep.sheet.${key}`)).join(', ') })
  }
  return props.result.variation === null ? t('flightPrep.sheet.missing', { fields: t('flightPrep.sheet.variation') })
    : props.result.compassHeading === null ? t('flightPrep.sheet.noDeviation') : null
})

const rows = computed(() => {
  const { correction, heading, magneticHeading, compassHeading, groundSpeed, duration, reverseHeading } = props.result
  const course = (value: number | null) => value === null ? '–' : formatCourse(value)
  return [
    { key: 'correction', value: correction === null ? '–' : formatAngle(correction, locale.value) },
    { key: 'heading', value: course(heading) },
    { key: 'magneticHeading', value: course(magneticHeading) },
    { key: 'compassHeading', value: course(compassHeading), main: true },
    { key: 'groundSpeed', value: groundSpeed === null ? '–' : `${formatNumber(groundSpeed, locale.value, 0, 'km/h')} / ${formatNumber(groundSpeed / UNIT_FACTORS.kmhPerKt, locale.value, 0, 'kt')}` },
    { key: 'duration', value: duration === null ? '–' : formatDuration(duration), main: true },
    { key: 'reverseHeading', value: course(reverseHeading) }
  ]
})
</script>
