<template>
  <section class="space-y-3" data-schedule>
    <h2 class="flex items-center gap-1 font-semibold text-highlighted">{{ $t('flightPrep.schedule.title') }} <HelpButton v-if="!print" topic="operations/flight-briefing#schedule" /></h2>
    <p v-if="!forecast.departure" class="text-sm text-muted" data-schedule-without-departure>{{ $t('flightPrep.schedule.noDeparture') }}</p>
    <template v-else>
      <p class="text-sm text-muted">{{ $t('flightPrep.schedule.hint') }}</p>
      <ol class="divide-y divide-default text-sm">
        <li v-for="(point, index) in content.points" :key="index" class="break-inside-avoid space-y-1 py-2" :data-schedule-point="index">
          <template v-if="index">
            <p class="text-muted tabular-nums" data-schedule-leg>
              {{ way(index - 1) }}
            </p>
            <p v-if="legs[index - 1]!.problem" class="font-medium text-warning" data-schedule-problem>{{ $t(`flightPrep.schedule.problems.${legs[index - 1]!.problem}`) }}</p>
            <p v-if="flown[index - 1]" class="text-muted tabular-nums" data-schedule-thermals>
              <template v-if="flown[index - 1]!.hour">{{ expected(flown[index - 1]!.hour!) }}</template>
              <template v-else-if="flown[index - 1]!.fit === 'UNKNOWN'">{{ $t('flightPrep.schedule.unknown') }}</template>
            </p>
            <p v-if="warning(index - 1)" class="flex items-start gap-1.5 font-medium text-error" data-schedule-warning><UIcon name="i-lucide-triangle-alert" class="mt-0.5 size-4 shrink-0" />{{ warning(index - 1) }}</p>
          </template>
          <p class="flex flex-wrap items-baseline justify-between gap-x-4">
            <span class="font-medium text-highlighted wrap-anywhere">{{ index + 1 }}. {{ pointLabel(point, index) }}</span>
            <span class="font-semibold text-highlighted tabular-nums" data-arrival>{{ arrivals[index] ? formatTimes(arrivals[index]!, locale) : '–' }}</span>
          </p>
        </li>
      </ol>
      <p v-if="total !== null" class="font-medium text-highlighted tabular-nums" data-schedule-total>{{ $t('flightPrep.schedule.total', { duration: formatDuration(total) }) }}</p>
      <UButton v-if="!print && proposals.length" color="neutral" variant="outline" icon="i-lucide-wand-sparkles" :label="$t('flightPrep.schedule.adopt')" class="max-w-full text-left" :ui="{ label: 'whitespace-normal' }" data-adopt-climb @click="adopt" />
      <p v-if="failed" class="text-sm text-error" role="alert" data-schedule-failed>{{ $t('flightPrep.schedule.thermalsFailed') }}</p>
      <FlightPrepWeatherSource direct :runs="runs" :problem="problem === 'OFF' ? null : problem" />
    </template>
  </section>
</template>

<script lang="ts" setup>
import type { RunInfo, ThermalHour, ThermalPoint } from '~/types/flight-preparation'

/** When the glider arrives where, with the time for circling, and whether the thermals last that long. `print`: in the briefing. */
defineProps<{ print?: boolean }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { content, measured, effective, results, forecast } = useRoutePlan()

const legs = computed(() => effective.value.map((leg, index) => scheduleLeg(leg, measured.value[index]!, content.value.aircraft)))
const arrivals = computed(() => forecast.value.departure ? arrivalsOf(forecast.value.departure, legs.value) : content.value.points.map(() => null))
const total = computed(() => totalOf(legs.value.map(leg => leg.duration)))

/** The middles of the legs stand for the way, rounded as finely as the maps are. */
const places = computed(() => legs.value.map((_, index) => {
  const [from, to] = [content.value.points[index]!, content.value.points[index + 1]!]
  if (!hasPosition(from) || !hasPosition(to)) return null
  const { lon, lat } = middleOf(from, to)
  return `${lon.toFixed(2)},${lat.toFixed(2)}`
}))
const wanted = computed(() => forecast.value.departure ? [...new Set(places.value.filter(place => place !== null))].join(' ') : '')
const thermals = shallowRef(new Map<string, ThermalPoint>())
const failed = ref(false)
let timer: ReturnType<typeof setTimeout> | undefined
const load = async () => {
  const asked = wanted.value
  const answers = await Promise.all(asked.split(' ').filter(place => !thermals.value.has(place)).map(async (place) => {
    const [lon, lat] = place.split(',')
    const { data, error } = await useAPI<ThermalPoint>('/flight-preparation/thermals/point', { method: 'GET', query: { lon: lon!, lat: lat! } })
    return { place, point: error.value ? null : data.value }
  }))
  if (asked !== wanted.value) return
  failed.value = answers.some(({ point }) => !point)
  thermals.value = new Map([...thermals.value, ...answers.flatMap(({ place, point }) => point ? [[place, point] as const] : [])])
}
watch(wanted, (value) => {
  clearTimeout(timer)
  failed.value = false
  if (value) timer = setTimeout(load, 300)
}, { immediate: true })
onBeforeUnmount(() => clearTimeout(timer))

const points = computed(() => places.value.map(place => place === null ? null : thermals.value.get(place) ?? null))
const flown = computed(() => legs.value.map((_, index) => {
  const [point, from, until] = [points.value[index], arrivals.value[index], arrivals.value[index + 1]]
  return point && point.problem !== 'OFF' && from && until ? thermalsDuring(point.hours, from, until) : null
}))
const problem = computed(() => points.value.find(point => point?.problem)?.problem ?? null)
const runs = computed(() => {
  const found = new Map<string, RunInfo>()
  flown.value.forEach((leg, index) => {
    const run = leg?.hour && points.value[index]!.runs.find(({ model }) => model === leg.hour!.step.model)
    if (run) found.set(run.model, run)
  })
  return [...found.values()]
})

const way = (index: number) => {
  const [{ duration, circling }, leg, distance] = [legs.value[index]!, effective.value[index]!, results.value[index]!.distance]
  return [
    formatNumber(distance, locale.value, 1, 'km'),
    duration === null ? '–' : formatDuration(duration),
    circling ? t('flightPrep.schedule.circling', { climb: leg.climb!.toLocaleString(locale.value) }) : t('flightPrep.schedule.straight')
  ].join(' · ')
}
const expected = ({ climb, ceiling, hint, step }: ThermalHour) => [
  t('flightPrep.schedule.expected', { time: formatHour(step.at, locale.value), climb: climb ? t('flightPrep.schedule.circling', { climb: formatNumber(climb, locale.value, 1) }) : t('flightPrep.thermals.noClimb') }),
  climb && ceiling !== null && t('flightPrep.schedule.ceiling', { height: formatHeight(ceiling, locale.value) }),
  hint !== 'NONE' && t(`flightPrep.thermals.codes.${hint}`),
  step.uncertain && t('flightPrep.thermals.uncertain')
].filter(Boolean).join(' · ')
/** Only for who needs the thermals: straight ahead without climbs says nothing about them. */
const warning = (index: number) => {
  const leg = flown.value[index]
  if (!leg || !legs.value[index]!.circling) return null
  return leg.fit === 'LATE' ? t('flightPrep.schedule.late', { time: formatHour(leg.end!, locale.value) }) : leg.fit === 'NONE' || leg.fit === 'EARLY' ? t(`flightPrep.schedule.${leg.fit === 'NONE' ? 'none' : 'early'}`) : null
}

/** Climb of the maps for legs without an entered one. */
const proposals = computed(() => flown.value.flatMap((leg, index) => content.value.legs[index]!.climb === null && leg?.hour?.climb ? [{ index, climb: Math.round(leg.hour.climb * 10) / 10 }] : []).filter(({ climb }) => climb > 0))
const adopt = () => proposals.value.forEach(({ index, climb }) => { content.value.legs[index]!.climb = climb })
</script>
