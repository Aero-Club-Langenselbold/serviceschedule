<template>
  <section class="space-y-3 rounded-xl border border-default bg-default p-4" :aria-label="$t('flightPrep.weather.title')" data-forecast-bar>
    <div class="flex flex-wrap items-end gap-x-6 gap-y-3">
      <h2 class="flex items-center gap-1 self-center font-semibold text-highlighted">{{ $t('flightPrep.weather.title') }} <HelpButton topic="operations/flight-weather" /></h2>
      <UFormField v-if="thermalsAvailable" :label="$t('flightPrep.thermals.map')"><USelect v-model="thermal" :items="thermalItems" class="w-64" data-thermal-layer /></UFormField>
      <template v-if="windAvailable">
        <USwitch v-model="view.wind" class="self-center" :label="$t('flightPrep.weather.barbs')" data-wind-switch />
        <UFormField :label="$t('flightPrep.weather.height')"><USelect v-model="view.height" :items="heights" :disabled="!view.wind" class="w-64" data-wind-height /></UFormField>
        <UFormField :label="$t('flightPrep.weather.model')"><USelect v-model="view.model" :items="models" class="w-64" data-forecast-model /></UFormField>
      </template>
    </div>
    <template v-if="step">
      <div class="flex flex-wrap gap-2" role="group" :aria-label="$t('flightPrep.weather.day')">
        <UButton
          v-for="day in days" :key="day.key" size="sm" :color="day.key === forecastDay(step.at) ? 'primary' : 'neutral'" :variant="day.key === forecastDay(step.at) ? 'solid' : 'outline'" :label="day.label"
          :aria-pressed="day.key === forecastDay(step.at)" data-forecast-day @click="goTo(day)"
        />
      </div>
      <div class="flex items-center gap-3">
        <UButton color="neutral" variant="outline" icon="i-lucide-chevron-left" :disabled="index === 0" :aria-label="$t('flightPrep.weather.earlier')" data-earlier @click="at = steps[index - 1]!.at" />
        <USlider :model-value="index" :min="0" :max="steps.length - 1" class="flex-1" :aria-label="$t('flightPrep.weather.time')" data-forecast-slider @update:model-value="value => at = steps[Number(value)]?.at ?? at" />
        <UButton color="neutral" variant="outline" icon="i-lucide-chevron-right" :disabled="index === steps.length - 1" :aria-label="$t('flightPrep.weather.later')" data-later @click="at = steps[index + 1]!.at" />
      </div>
      <p class="font-medium text-highlighted tabular-nums" role="status" data-forecast-time>{{ $t('flightPrep.weather.valid', { time: formatTimes(step.at, locale), model: MODEL_NAMES[step.model] }) }}</p>
    </template>
    <FlightPrepThermalLegend v-if="thermalsAvailable && view.thermal" :failed="thermalMapFailed" />
    <template v-if="view.wind && wind">
      <p v-if="wind.incomplete" class="text-sm text-warning" data-wind-incomplete>{{ $t('flightPrep.weather.incomplete') }}</p>
      <p v-else-if="!wind.points.length && !wind.problem" class="text-sm text-muted" data-wind-empty>{{ $t('flightPrep.weather.noWind') }}</p>
    </template>
    <p v-if="failed || (view.wind && windFailed)" class="text-sm text-error" role="alert" data-forecast-failed>{{ $t('flightPrep.weather.loadError') }}</p>
    <FlightPrepWeatherSource v-if="timeline && windAvailable" :runs="view.wind && wind?.runs.length ? wind.runs : timeline.runs" :problem="(view.wind ? wind?.problem : null) ?? timeline.problem" />
  </section>
</template>

<script lang="ts" setup>
import type { WindMap } from '~/types/flight-preparation'

/** The hour, height and model the weather on the map is for. `wind`: what the map shows right now. */
defineProps<{ wind: WindMap | null, windFailed: boolean, thermalMapFailed?: boolean }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { timeline, failed, at, view, steps, index, step, windAvailable, thermalsAvailable } = useForecast()

const NO_MAP = 'NONE'
const thermalItems = computed(() => [{ value: NO_MAP, label: t('flightPrep.thermals.none') }, ...THERMAL_LAYERS.map(value => ({ value: value as string, label: t(`flightPrep.thermals.layers.${value}`) }))])
const thermal = computed({ get: () => view.value.thermal as string ?? NO_MAP, set: value => { view.value.thermal = THERMAL_LAYERS.find(layer => layer === value) ?? null } })

const heights = computed(() => (timeline.value?.heights ?? [0]).map(value => ({ value, label: value ? formatHeight(value, locale.value) : t('flightPrep.weather.ground') })))
const models = computed(() => MODEL_CHOICES.map(value => ({ value, label: value === 'AUTO' ? t('flightPrep.weather.auto') : MODEL_NAMES[value] })))

const days = computed(() => {
  const found = new Map<string, { key: string, label: string, hours: string[] }>()
  for (const { at: hour } of steps.value) {
    const key = forecastDay(hour)
    if (!found.has(key)) found.set(key, { key, label: formatForecastDay(hour, locale.value), hours: [] })
    found.get(key)!.hours.push(hour)
  }
  return [...found.values()]
})
/** The same time of the other day, or the nearest one there is. */
const goTo = ({ hours }: { hours: string[] }) => {
  const minutes = (hour: string) => new Date(hour).getHours() * 60 + new Date(hour).getMinutes()
  const wanted = minutes(step.value!.at)
  at.value = hours.reduce((best, hour) => Math.abs(minutes(hour) - wanted) < Math.abs(minutes(best) - wanted) ? hour : best)
}
</script>
