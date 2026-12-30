<template>
  <AppPage :title="$t('flightPrep.sheet.title')" :description="$t('flightPrep.sheet.description')" width="full" back="/flight-preparation" :back-label="$t('flightPrep.title')">
    <template #actions>
      <UButton to="/flight-preparation/print" color="neutral" variant="outline" icon="i-lucide-printer" :label="$t('flightPrep.print.title')" data-print-sheet />
    </template>
    <div class="space-y-4" data-calculation>
      <UAlert color="warning" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('flightPrep.disclaimer')" />
      <FlightPrepRouteActions />
      <FlightPrepAircraftHead v-model="content.aircraft" :choices="aircraft" @choose="chooseAircraft" />
      <UAlert v-if="outdatedModel" color="warning" variant="subtle" icon="i-lucide-compass" :description="$t('flightPrep.sheet.outdatedModel')" data-outdated-model />
      <FlightPrepRouteForecast />
      <div class="grid items-start gap-4 lg:grid-cols-2 2xl:grid-cols-3">
        <FlightPrepLegCard
          v-for="(_, index) in content.legs" :key="index" v-model="content.legs[index]!" :index="index" :from="content.points[index]!" :to="content.points[index + 1]!" :measured="measured[index]!" :result="results[index]!" :effective="effective[index]!" :forecast="forecasts[index]!"
          :several="content.legs.length > 1" @edited="edited(index)" @apply-to-all="applyToAll(index)"
        />
      </div>
      <div class="flex flex-wrap items-center gap-3">
        <UButton color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('flightPrep.sheet.addLeg')" :disabled="isRouteTooLong(content.points.length + 1)" data-add-leg @click="addPoint()" />
        <UButton v-if="content.legs.length > 1" color="neutral" variant="ghost" icon="i-lucide-minus" :label="$t('flightPrep.sheet.removeLeg')" data-remove-leg @click="removePoint(content.points.length - 1)" />
        <p v-if="content.legs.length > 1" class="font-medium text-highlighted tabular-nums" data-sheet-total>{{ $t('flightPrep.sheet.total', { distance: formatNumber(total.distance, locale, 1, 'km'), duration: total.duration === null ? '–' : formatDuration(total.duration) }) }}</p>
      </div>
      <FlightPrepSchedule class="rounded-xl border border-default bg-default p-4" />
      <div class="grid items-start gap-4 lg:grid-cols-2">
        <section class="space-y-3 rounded-xl border border-default bg-default p-4">
          <UFormField :label="$t('flightPrep.sheet.weather')"><UTextarea :model-value="content.weather ?? ''" :rows="3" autoresize maxlength="2000" class="w-full" @update:model-value="value => content.weather = String(value) || null" /></UFormField>
          <UFormField :label="$t('flightPrep.sheet.remarks')"><UTextarea :model-value="content.remarks ?? ''" :rows="3" autoresize maxlength="2000" class="w-full" @update:model-value="value => content.remarks = String(value) || null" /></UFormField>
        </section>
        <FlightPrepUnitConverter />
      </div>
    </div>
  </AppPage>
</template>

<script lang="ts" setup>
import type { PrepAircraft } from '~/types/flight-preparation'

/** The form "Kursberechnung" for the route being planned; also without map and places as a plain calculator. */
const { t } = useI18n()
const locale = computed(() => t('app.dateLocale'))

definePageMeta({
  help: 'operations/course-calculation',
  modules: ['FLIGHT_PREPARATION'],
  middleware: ['authenticated']
})

const { content, measured, results, effective, forecasts, total, addPoint, removePoint, startForm, applyToAll, chooseAircraft } = useRoutePlan()
startForm()
// cleared or emptied: the form always has a leg
watch(() => content.value.points.length, startForm)

const outdatedModel = !isMagneticModelValid(decimalYear(new Date()))

const { achievementsEnabled } = useAchievements()
const reported = useState('windTriangleReported', () => false)
/** The first wind triangle with values of the member earns a trophy; it is calculated here, so the page reports it. */
const edited = async (index: number) => {
  await nextTick()
  if (reported.value || !achievementsEnabled.value || !content.value.legs[index]?.windSpeed || results.value[index]?.groundSpeed == null) return
  reported.value = true
  const { error } = await useAPI('/achievements/wind-triangle', { method: 'POST' })
  if (error.value) reported.value = false
}

const { data } = await useAPI<PrepAircraft[]>('/flight-preparation/aircraft', { method: 'GET' })
const aircraft = data.value ?? []
</script>
