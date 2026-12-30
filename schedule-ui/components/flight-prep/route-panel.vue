<template>
  <section class="space-y-4 rounded-xl border border-default bg-default p-4" data-route-panel>
    <div class="flex flex-wrap items-center justify-between gap-3">
      <h2 class="flex items-center gap-1 text-lg font-semibold text-highlighted">{{ plan.name || $t('flightPrep.route.title') }} <UBadge v-if="changed && !blank" color="warning" variant="subtle" size="sm" :label="$t('flightPrep.route.unsaved')" data-unsaved /> <HelpButton topic="operations/flight-planning" /></h2>
      <FlightPrepRouteActions />
    </div>
    <p v-if="blank" class="text-muted" data-no-points>{{ $t('flightPrep.route.empty') }}</p>
    <template v-else>
      <ol class="space-y-1">
        <template v-for="(point, index) in content.points" :key="index">
          <li class="flex items-center gap-2" :data-point="index">
            <span class="flex size-7 shrink-0 items-center justify-center rounded-full bg-primary text-xs font-semibold text-inverted">{{ index + 1 }}</span>
            <div class="min-w-0 flex-1 sm:flex sm:items-center sm:gap-3">
              <UInput v-model="point.name" maxlength="100" class="w-full sm:max-w-72" :placeholder="`WP ${index + 1}`" :aria-label="$t('flightPrep.route.pointName', { number: index + 1 })" />
              <span class="text-xs text-muted tabular-nums">{{ hasPosition(point) ? formatPosition(point, locale) : $t('flightPrep.route.noPosition') }}</span>
            </div>
            <UButton color="neutral" variant="ghost" size="sm" icon="i-lucide-arrow-up" :disabled="index === 0" :aria-label="$t('flightPrep.route.up')" data-up @click="swapPoints(index - 1)" />
            <UButton color="neutral" variant="ghost" size="sm" icon="i-lucide-arrow-down" :disabled="index === content.points.length - 1" :aria-label="$t('flightPrep.route.down')" data-down @click="swapPoints(index)" />
            <UButton color="error" variant="ghost" size="sm" icon="i-lucide-x" :aria-label="$t('flightPrep.route.remove')" data-remove @click="removePoint(index)" />
          </li>
          <li v-if="results[index]" class="ml-3 border-l-2 border-default py-1 pl-6 text-sm text-muted tabular-nums" :data-leg-line="index">
            {{ lineOf(index) }}
          </li>
        </template>
      </ol>
      <div class="flex flex-wrap items-center justify-between gap-3 border-t border-default pt-3">
        <p class="font-medium text-highlighted tabular-nums" data-total>{{ $t('flightPrep.route.total', { distance: formatNumber(total.distance, locale, 1, 'km') }) }}<template v-if="total.duration !== null"> · {{ formatDuration(total.duration) }}</template></p>
        <div class="flex flex-wrap gap-2">
          <UButton color="neutral" variant="outline" icon="i-lucide-arrow-left-right" :label="$t('flightPrep.route.reverse')" :disabled="content.points.length < 2" data-reverse @click="reverse" />
          <UButton v-if="closable" color="neutral" variant="outline" icon="i-lucide-refresh-ccw" :label="$t('flightPrep.route.close')" data-close-route @click="addPoint({ ...content.points[0]! })" />
          <UButton to="/flight-preparation/calculation" icon="i-lucide-calculator" :label="$t('flightPrep.sheet.title')" data-to-calculation />
        </div>
      </div>
      <FlightPrepRouteForecast v-if="placed" />
      <FlightPrepRouteAirspaces v-if="aviation && placed" :points="content.points" :altitudes="content.legs.map(leg => leg.altitude)" :distances="results.map(leg => leg.distance)" class="border-t border-default pt-4" />
    </template>
  </section>
</template>

<script lang="ts" setup>
/** The places of the route with course and distance of its legs, and what lies on the way. */
defineProps<{ aviation: boolean }>()

const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))
const { plan, content, changed, blank, results, total, addPoint, removePoint, swapPoints, reverse } = useRoutePlan()

const placed = computed(() => content.value.points.length > 1 && content.value.points.every(hasPosition))
const closable = computed(() => {
  const { points } = content.value
  const [first, last] = [points[0], points.at(-1)]
  return points.length > 2 && !!first && hasPosition(first) && (first.lon !== last!.lon || first.lat !== last!.lat)
})

const lineOf = (index: number) => {
  const leg = results.value[index]!
  return [
    leg.course === null ? null : t('flightPrep.route.course', { course: formatCourse(leg.course) }),
    leg.distance === null ? null : formatNumber(leg.distance, locale.value, 1, 'km'),
    leg.variation === null ? null : t('flightPrep.route.variation', { variation: formatAngle(leg.variation, locale.value) }),
    leg.impossible ? t('flightPrep.sheet.impossible') : leg.compassHeading === null ? null : t('flightPrep.route.compass', { heading: formatCourse(leg.compassHeading) }),
    leg.duration === null ? null : formatDuration(leg.duration)
  ].filter(Boolean).join(' · ') || t('flightPrep.route.nothingYet')
}
</script>
