<template>
  <section class="space-y-3" :aria-label="$t('flightPrep.thermals.title')" data-thermal-place>
    <h3 class="flex flex-wrap items-center gap-2 font-semibold text-highlighted">
      <span class="flex items-center gap-1">{{ $t('flightPrep.thermals.title') }} <HelpButton topic="operations/flight-thermals#place" /></span>
      <FlightPrepThermalMarks v-if="hour" :step="hour.step" />
    </h3>
    <p v-if="failed" class="text-sm text-error" role="alert" data-thermals-failed>{{ $t('flightPrep.weather.loadError') }}</p>
    <p v-else-if="!point" class="text-sm text-muted" role="status">{{ $t('flightPrep.weather.loading') }}</p>
    <template v-else>
      <template v-if="hour">
        <p class="text-sm text-muted">{{ $t('flightPrep.weather.valid', { time: formatTimes(hour.step.at, locale), model: MODEL_NAMES[hour.step.model] }) }}</p>
        <UAlert v-if="hour.hint !== 'NONE'" color="warning" variant="subtle" icon="i-lucide-triangle-alert" :title="$t(`flightPrep.thermals.codes.${hour.hint}`)" :description="$t(`flightPrep.thermals.hints.${hour.hint}`)" data-thermal-hint />
        <dl class="grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
          <div v-for="fact in facts" :key="fact.key" class="rounded-lg bg-elevated p-3" :data-thermal-fact="fact.key">
            <dt class="text-muted">{{ $t(`flightPrep.thermals.${fact.key}`) }}</dt>
            <dd class="text-base font-semibold text-highlighted tabular-nums">{{ fact.value }}</dd>
            <dd v-if="fact.more" class="text-muted tabular-nums">{{ fact.more }}</dd>
          </div>
        </dl>
        <p class="text-xs text-muted">{{ $t('flightPrep.thermals.placeHint') }}</p>
      </template>
      <p v-else-if="point.hours.length" class="text-sm text-muted" data-no-thermal-hour>{{ $t('flightPrep.thermals.noHour') }}</p>
      <p v-else-if="!point.problem" class="text-sm text-muted" data-no-thermals-here>{{ $t('flightPrep.thermals.notHere') }}</p>
      <div v-if="day.length" class="overflow-x-auto">
        <table class="w-full min-w-160 text-sm tabular-nums" data-thermal-course>
          <thead><tr class="border-b border-default text-left text-muted"><th v-for="column in COLUMNS" :key="column" class="py-1 pr-3 font-medium">{{ $t(`flightPrep.thermals.${column}`) }}</th></tr></thead>
          <tbody>
            <tr v-for="row in day" :key="row.step.at" class="border-b border-default" :class="{ 'bg-primary/10 font-medium': row.step.at === at }" :data-thermal-hour="row.step.at">
              <td class="py-1 pr-3"><button type="button" class="cursor-pointer underline" :aria-pressed="row.step.at === at" @click="at = row.step.at">{{ formatHour(row.step.at, locale) }}</button></td>
              <td class="py-1 pr-3">{{ climb(row) }}</td>
              <td class="py-1 pr-3">{{ height(row.ceiling) }}</td>
              <td class="py-1 pr-3">{{ base(row) }}</td>
              <td class="py-1 pr-3">{{ formatNumber(row.cover, locale, 0, '%') }}</td>
              <td class="py-1 pr-3">{{ row.hint === 'NONE' ? '–' : $t(`flightPrep.thermals.codes.${row.hint}`) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <FlightPrepWeatherSource direct :runs="point.runs" :problem="point.problem" />
    </template>
  </section>
</template>

<script lang="ts" setup>
import type { ThermalHour, ThermalPoint } from '~/types/flight-preparation'

/** The thermals at a place: the hour chosen in the timeline and its day. */
const props = defineProps<{ lon: number, lat: number }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { at } = useForecast()

const COLUMNS = ['time', 'climb', 'ceiling', 'cloudBase', 'cover', 'hint'] as const

const point = ref<ThermalPoint | null>(null)
const failed = ref(false)
watch(() => [props.lon, props.lat] as const, async ([lon, lat]) => {
  point.value = null
  failed.value = false
  const { data, error } = await useAPI<ThermalPoint>('/flight-preparation/thermals/point', { method: 'GET', query: { lon, lat } })
  // another place meanwhile
  if (lon !== props.lon || lat !== props.lat) return
  failed.value = !!error.value || !data.value
  point.value = data.value ?? null
}, { immediate: true })

const hour = computed(() => point.value?.hours.find(({ step }) => step.at === at.value) ?? null)
const day = computed(() => at.value ? (point.value?.hours ?? []).filter(({ step }) => forecastDay(step.at) === forecastDay(at.value!)) : [])

const height = (value: number | null) => value === null ? '–' : formatHeight(value, locale.value)
const aboveGround = (value: number | null) => value === null || point.value?.terrain == null ? undefined : t('flightPrep.weather.aboveGround', { height: (value - point.value.terrain).toLocaleString(locale.value) })
const climb = ({ climb: value }: ThermalHour) => value ? formatNumber(value, locale.value, 1, 'm/s') : t('flightPrep.thermals.noClimb')
const base = ({ cloudBase, cloudSource }: ThermalHour) => cloudSource === 'BLUE' ? t('flightPrep.thermals.codes.BLUE') : height(cloudBase)
const facts = computed(() => hour.value && [
  { key: 'climb', value: climb(hour.value), more: undefined },
  { key: 'ceiling', value: height(hour.value.ceiling), more: aboveGround(hour.value.ceiling) },
  { key: 'cloudBase', value: base(hour.value), more: [aboveGround(hour.value.cloudBase), hour.value.cloudSource === 'OTHER' && t('flightPrep.thermals.notOfThermals')].filter(Boolean).join(', ') },
  // to check the cloud base
  { key: 'condensation', value: height(hour.value.condensation), more: aboveGround(hour.value.condensation) }
])
</script>
