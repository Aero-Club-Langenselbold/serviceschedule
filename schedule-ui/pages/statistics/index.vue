<template>
  <AppPage :title="$t('statistics.title')" :description="$t('statistics.description')" width="full">
    <template #actions>
      <div class="flex flex-wrap items-end gap-2" data-period-filter>
        <USelect v-model="preset" :items="presetItems" class="w-44" :aria-label="$t('statistics.period.label')" data-period-preset />
        <template v-if="preset === 'custom'">
          <UInput v-model="customFrom" type="date" :aria-label="$t('statistics.period.from')" :max="customTo" data-period-from />
          <UInput v-model="customTo" type="date" :aria-label="$t('statistics.period.to')" :min="customFrom" data-period-to />
          <UButton icon="i-lucide-check" :disabled="!customValid" data-period-apply @click="applyCustom">{{ $t('statistics.period.apply') }}</UButton>
        </template>
      </div>
    </template>

    <p class="mb-3 text-sm text-muted" data-period-label>{{ $t('statistics.period.showing', { from: formatDay(period.from), to: formatDay(period.to) }) }}</p>

    <!-- scrolls sideways on phones instead of cutting the labels -->
    <UTabs
      v-model="tab" :items="tabItems" :content="false" variant="link" class="mb-4"
      :ui="{ list: 'overflow-x-auto overflow-y-hidden', trigger: 'shrink-0 grow-0', label: 'whitespace-nowrap overflow-visible' }"
    />

    <div v-if="tab === 'operations'" class="space-y-8">
      <div v-if="uses('WINCH')">
        <h2 class="mb-3 text-lg font-semibold text-highlighted">{{ $t('statistics.winch.title') }}</h2>
        <StatisticsWinchSection :period="period" />
      </div>
      <div v-if="uses('CHECKLISTS')">
        <h2 class="mb-3 text-lg font-semibold text-highlighted">{{ $t('statistics.checklists.title') }}</h2>
        <StatisticsChecklistSection :period="period" />
      </div>
    </div>
    <StatisticsMaintenanceSection v-else-if="tab === 'maintenance'" :period="period" />
    <div v-else-if="tab === 'defects'" class="space-y-8">
      <div v-if="uses('DEFECTS')">
        <h2 class="mb-3 text-lg font-semibold text-highlighted">{{ $t('statistics.defects.title') }}</h2>
        <StatisticsDefectSection :period="period" />
      </div>
      <div v-if="uses('INVENTORY')">
        <h2 class="mb-3 text-lg font-semibold text-highlighted">{{ $t('statistics.inventory.title') }}</h2>
        <StatisticsInventorySection :period="period" />
      </div>
    </div>
    <StatisticsAlarmSection v-else-if="tab === 'alarm'" :period="period" />
    <StatisticsScheduleSection v-else-if="tab === 'schedule'" :period="period" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { PeriodPreset, StatisticsArea } from '~/composables/useStatistics'
import type { StatisticsPeriod } from '~/types/statistics'

/**
 * Statistics of every area the user administers, one tab per area (the backend checks the same rights). Tab and period
 * live in the URL (?tab=&from=&to=); the period is the current year by default.
 */
const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const { areas } = useStatistics()
// the sections of a tab follow the modules of the club
const { uses } = useClubsStore()
const { formatDay } = useMaintenance()

const AREA_ICONS: Record<StatisticsArea, string> = {
  operations: 'i-lucide-clipboard-check',
  maintenance: 'i-lucide-wrench',
  defects: 'i-lucide-triangle-alert',
  alarm: 'i-lucide-bell',
  schedule: 'i-lucide-calendar-days'
}
const tabItems = computed(() => areas.value.map(area => ({ label: t(`statistics.areas.${area}`), value: area, icon: AREA_ICONS[area] })))

const initialPeriod = (): StatisticsPeriod => isIsoDay(route.query.from) && isIsoDay(route.query.to) && route.query.from <= route.query.to
  ? { from: route.query.from, to: route.query.to }
  : presetPeriod('currentYear')

const period = ref<StatisticsPeriod>(initialPeriod())
const preset = ref<PeriodPreset>(matchingPreset(period.value))
const customFrom = ref(period.value.from)
const customTo = ref(period.value.to)
const customValid = computed(() => isIsoDay(customFrom.value) && isIsoDay(customTo.value) && customFrom.value <= customTo.value)

const tab = ref<StatisticsArea | undefined>(areas.value.includes(route.query.tab as StatisticsArea) ? route.query.tab as StatisticsArea : areas.value[0])

const presetItems = computed(() => (['currentYear', 'previousYear', 'last12Months', 'custom'] as const)
  .map(value => ({ label: t(`statistics.period.presets.${value}`), value })))

watch(preset, value => {
  if (value !== 'custom') {
    period.value = presetPeriod(value)
    customFrom.value = period.value.from
    customTo.value = period.value.to
  }
})

const applyCustom = () => {
  if (customValid.value) {
    period.value = { from: customFrom.value, to: customTo.value }
  }
}

// the URL always carries tab and period, so the view can be bookmarked or shared
const syncUrl = () => router.replace({ query: { ...route.query, tab: tab.value, from: period.value.from, to: period.value.to } })
watch([tab, period], syncUrl)
onMounted(syncUrl)

definePageMeta({
  help: 'statistics/overview',
  modules: ['STATISTICS'],
  middleware: ['authenticated', 'statistics']
})
</script>
