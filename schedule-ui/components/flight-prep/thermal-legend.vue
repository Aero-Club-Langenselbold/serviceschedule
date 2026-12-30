<template>
  <div class="space-y-2 rounded-lg bg-elevated p-3" data-thermal-legend>
    <h3 class="flex flex-wrap items-center gap-2 font-medium text-highlighted">
      <span class="flex items-center gap-1">{{ $t(`flightPrep.thermals.layers.${view.thermal}`) }} <HelpButton topic="operations/flight-thermals" /></span>
      <FlightPrepThermalMarks v-if="thermalStep" :step="thermalStep" />
    </h3>
    <p v-if="!thermals?.steps.length" class="text-sm text-muted" data-no-thermals>{{ $t('flightPrep.thermals.notYet') }}</p>
    <p v-else-if="!thermalStep" class="text-sm text-muted" data-no-thermal-hour>{{ $t('flightPrep.thermals.noHour') }}</p>
    <template v-else>
      <ul class="flex flex-wrap gap-x-4 gap-y-1 text-sm tabular-nums">
        <li v-for="item in legend" :key="item.color" class="flex items-center gap-2" data-legend-step><span class="h-3 w-6 shrink-0 rounded-sm border border-default" :style="{ backgroundColor: item.color }" aria-hidden="true" />{{ item.label }}</li>
      </ul>
      <div v-if="densities.length" class="flex flex-wrap gap-x-4 gap-y-1 text-sm tabular-nums" data-densities>
        <span class="text-muted">{{ $t('flightPrep.thermals.density') }}</span>
        <span v-for="item in densities" :key="item.label" class="flex items-center gap-2" data-density><span class="h-3 w-6 shrink-0 rounded-sm border border-default" :style="{ backgroundColor: item.color, opacity: item.opacity }" aria-hidden="true" />{{ item.label }}</span>
      </div>
      <p class="text-sm text-muted">{{ $t(`flightPrep.thermals.about.${view.thermal}`, { sink: formatNumber(thermals.ownSink, locale, 1, 'm/s') }) }}</p>
      <p v-if="failed || thermalsFailed" class="text-sm text-error" role="alert" data-thermal-map-failed>{{ $t('flightPrep.weather.loadError') }}</p>
    </template>
    <FlightPrepWeatherSource direct :runs="shownRuns" :problem="thermals?.problem" />
  </div>
</template>

<script lang="ts" setup>
import type { ThermalLayer } from '~/types/flight-preparation'

/** Colours, meaning and source of the thermal map that is shown. `failed`: a part of the map did not load. */
defineProps<{ failed?: boolean }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { thermals, thermalsFailed, thermalStep, view } = useForecast()

const UNITS: Record<ThermalLayer, string> = { CLIMB: 'm/s', CEILING: 'm MSL', CLOUD_BASE: 'm MSL', COVER: 'm/s', HINTS: '' }
const info = computed(() => thermals.value?.layers.find(({ layer }) => layer === view.value.thermal))
const legend = computed(() => {
  const layer = view.value.thermal
  const steps = info.value?.legend ?? []
  const values = steps.filter(({ from }) => from != null)
  return layer ? steps.map(step => ({ color: step.color, label: step.code ? t(`flightPrep.thermals.codes.${step.code}`) : formatLegendRange(values, values.indexOf(step), UNITS[layer], locale.value) })) : []
})
/** The colours get stronger with the cover, shown for the grey one so it is not taken for a climb. */
const densities = computed(() => {
  const steps = info.value?.densities ?? []
  const ranges = steps.map(({ from }) => ({ from, code: null, color: '' }))
  return steps.map(({ opacity }, index) => ({ opacity, color: info.value!.legend[0]!.color, label: formatLegendRange(ranges, index, '%', locale.value) }))
})
/** Only the one the hour comes from. */
const shownRuns = computed(() => (thermals.value?.runs ?? []).filter(({ model }) => !thermalStep.value || model === thermalStep.value.model))
</script>
