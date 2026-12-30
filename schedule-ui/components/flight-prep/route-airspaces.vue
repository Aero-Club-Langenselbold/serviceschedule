<template>
  <section class="space-y-3" data-route-airspaces>
    <div class="flex flex-wrap items-center justify-between gap-2">
      <h2 class="flex items-center gap-1 font-semibold text-highlighted">{{ $t('flightPrep.check.title') }} <HelpButton v-if="!print" topic="operations/flight-planning#airspaces" /></h2>
      <USwitch v-if="hidden && !print" v-model="all" :label="$t('flightPrep.check.all', { count: hidden })" data-show-all />
    </div>
    <p v-if="failed" class="text-sm text-error" role="alert" data-check-failed>{{ $t('flightPrep.check.error') }}</p>
    <p v-else-if="!check" class="text-sm text-muted" role="status">{{ $t('flightPrep.check.loading') }}</p>
    <p v-else-if="!check.available" class="text-sm text-muted" data-check-unavailable>{{ $t('flightPrep.check.unavailable') }}</p>
    <template v-else>
      <p class="text-sm text-muted">{{ $t('flightPrep.check.hint') }}</p>
      <UAlert v-if="check.legs.some(leg => leg.truncated)" color="error" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('flightPrep.check.truncated')" data-check-truncated />
      <div v-for="(leg, index) in legs" :key="index" class="space-y-1" :data-checked-leg="index">
        <h3 class="text-sm font-medium text-highlighted wrap-anywhere">
          {{ pointLabel(points[index], index) }} – {{ pointLabel(points[index + 1], index + 1) }}
          <span class="font-normal text-muted">({{ altitudes[index] === null ? $t('flightPrep.check.noAltitude') : `${altitudes[index]!.toLocaleString(locale)} m MSL` }})</span>
        </h3>
        <p v-if="!leg.length" class="text-sm text-muted">{{ $t('flightPrep.check.none') }}</p>
        <ul v-else class="space-y-1">
          <li v-for="crossing in leg" :key="crossing.airspace.id" class="flex flex-wrap items-baseline gap-x-3 gap-y-0.5 border-l-4 py-0.5 pl-3 text-sm" :style="{ borderColor: `var(${AIRSPACE_COLORS[crossing.airspace.group]})` }" :data-crossing="crossing.airspace.id">
            <UBadge :color="COLORS[crossing.relation]" variant="subtle" size="sm" :label="$t(`flightPrep.check.relations.${crossing.relation}`)" data-relation />
            <span class="font-medium text-highlighted wrap-anywhere">{{ crossing.airspace.name }}</span>
            <span class="text-muted">{{ $t(`flightPrep.types.${crossing.airspace.type}`) }}<template v-if="crossing.airspace.airspaceClass.length === 1"> · {{ $t('flightPrep.selection.airspaceClass', { name: crossing.airspace.airspaceClass }) }}</template></span>
            <span class="tabular-nums">{{ formatLimit(crossing.airspace.lower) }} – {{ formatLimit(crossing.airspace.upper) }}</span>
            <span class="text-muted tabular-nums" data-where>{{ where(crossing, index) }}</span>
          </li>
        </ul>
      </div>
      <p v-if="print && hidden" class="text-sm text-muted" data-omitted>{{ $t('flightPrep.check.omitted', { count: hidden }) }}</p>
      <p v-if="check.loadedAt" class="text-xs text-muted" data-check-source>{{ $t('flightPrep.loadedAt', { time: formatTimes(check.loadedAt, locale) }) }} <ULink to="https://www.openaip.net" target="_blank" rel="noopener noreferrer" class="underline">openAIP</ULink> (CC BY-NC 4.0)</p>
    </template>
  </section>
</template>

<script lang="ts" setup>
import type { AirspaceCheck, AirspaceCrossing, AirspaceRelation, RoutePoint } from '~/types/flight-preparation'

/** The airspaces along the route, asked from the own server whenever places or altitudes change. `print`: in the briefing. */
const props = defineProps<{ points: RoutePoint[], altitudes: (number | null)[], distances: (number | null)[], print?: boolean }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))

const COLORS = { INSIDE: 'error', NEAR: 'warning', UNKNOWN: 'warning', BELOW: 'neutral', ABOVE: 'neutral' } as const satisfies Record<AirspaceRelation, string>

const check = ref<AirspaceCheck | null>(null)
const failed = ref(false)
const all = ref(false)

/** What a glider need not care about: passed below or above, or nearly everywhere and without clearance. */
const minor = ({ relation, airspace }: AirspaceCrossing) => relation === 'BELOW' || relation === 'ABOVE' || airspace.group === 'CLASS_E' || airspace.group === 'INFORMATION'
const hidden = computed(() => check.value?.legs.reduce((sum, leg) => sum + leg.crossings.filter(minor).length, 0) ?? 0)
const legs = computed(() => check.value?.legs.map(leg => leg.crossings.filter(crossing => all.value || !minor(crossing))) ?? [])

const where = ({ sections, distanceKm }: AirspaceCrossing, index: number) => {
  const km = (value: number) => formatNumber(value, locale.value, 1)
  const length = props.distances[index] ?? 0
  return sections.length ? sections.map(({ from, to }) => t('flightPrep.check.section', { from: km(from * length), to: km(to * length) })).join(', ') : t('flightPrep.check.beside', { distance: km(distanceKm) })
}

const request = computed(() => JSON.stringify({
  legs: props.points.slice(1).map((to, index) => {
    const from = props.points[index]!
    return { from: { lon: from.lon, lat: from.lat }, to: { lon: to.lon, lat: to.lat }, altitude: props.altitudes[index] ?? null }
  })
}))
let timer: ReturnType<typeof setTimeout> | undefined
const ask = async () => {
  const asked = request.value
  const { data, error } = await useAPI<AirspaceCheck>('/flight-preparation/airspace-check', { method: 'POST', body: JSON.parse(asked) })
  // changed meanwhile: an answer for another route would be wrong
  if (asked !== request.value) return
  failed.value = !!error.value || !data.value
  check.value = data.value ?? null
}
watch(request, () => {
  // nothing old may stand beside the new route
  check.value = null
  failed.value = false
  clearTimeout(timer)
  timer = setTimeout(ask, 500)
}, { immediate: true })
onBeforeUnmount(() => clearTimeout(timer))
</script>
