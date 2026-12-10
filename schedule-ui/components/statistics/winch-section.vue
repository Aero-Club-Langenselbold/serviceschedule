<template>
  <div class="space-y-4" data-statistics-section="winch">
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="flex flex-wrap items-center gap-2" data-incident-filter>
        <span class="text-sm text-muted">{{ $t('statistics.winch.filterTypes') }}</span>
        <UButton
          v-for="type in stats.incidentTypes" :key="type.id" size="sm" :variant="selected.includes(type.id) ? 'subtle' : 'outline'"
          :color="selected.includes(type.id) ? 'primary' : 'neutral'" :aria-pressed="selected.includes(type.id)" :data-incident-type="type.id"
          @click="toggle(type.id)"
        >
          <span class="size-2.5 rounded-full" :style="{ backgroundColor: `var(--chart-${typeColor(type.id)})` }" />
          {{ type.name }}
        </UButton>
      </div>

      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="winch-days" :label="$t('statistics.winch.days')" :value="formatNumber(stats.days)" />
        <StatisticsTile id="winch-launches" :label="$t('statistics.winch.launches')" :value="formatNumber(stats.launches)" />
        <StatisticsTile id="winch-incidents" :label="$t('statistics.winch.incidents')" :value="formatNumber(incidentTotal)" />
        <StatisticsTile id="winch-rate" :label="$t('statistics.winch.rate')" :value="rate(incidentTotal, stats.launches)" :hint="$t('statistics.winch.rateHint')" />
      </div>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="winch-launch-months" :title="$t('statistics.winch.launchesPerMonth')">
          <StatisticsChart :title="$t('statistics.winch.launchesPerMonth')" :labels="monthLabels" :series="[{ label: $t('statistics.winch.launches'), data: stats.months.map(month => month.launches), color: 1 }]" />
        </StatisticsCard>
        <StatisticsCard id="winch-incident-months" :title="$t('statistics.winch.incidentsPerMonth')">
          <StatisticsChart :title="$t('statistics.winch.incidentsPerMonth')" :labels="monthLabels" :series="incidentSeries" stacked />
        </StatisticsCard>
      </div>

      <StatisticsCard id="winch-ropes" :title="$t('statistics.winch.perRope')" :description="$t('statistics.winch.perRopeDescription')">
        <DataTable :data="stats.ropes" :columns="ropeColumns" />
      </StatisticsCard>

      <StatisticsCard id="winch-retired-ropes" :title="$t('statistics.winch.retiredRopes')" :description="$t('statistics.winch.retiredRopesDescription')">
        <DataTable v-if="stats.retiredRopes.length" :data="stats.retiredRopes" :columns="retiredColumns" />
        <p v-else class="text-sm text-muted" data-no-retired-ropes>{{ $t('statistics.winch.noRetiredRopes') }}</p>
      </StatisticsCard>

      <StatisticsCard id="winch-drivers" :title="$t('statistics.winch.perDriver')" :description="$t('statistics.winch.perDriverDescription')">
        <StatisticsChart
          v-if="stats.drivers.length" class="mb-4" :title="$t('statistics.winch.perDriver')" horizontal :labels="stats.drivers.map(row => personName(row.driver))"
          :series="[{ label: $t('statistics.winch.launches'), data: stats.drivers.map(row => row.launches), color: 1 }]"
        />
        <DataTable :data="stats.drivers" :columns="driverColumns" />
      </StatisticsCard>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { Counts, StatisticsPeriod, WinchRetiredRope, WinchStatistics } from '~/types/statistics'

/**
 * Winch book: winch days, launches and incidents per rope, driver and month; incidents can be filtered by type. Retired
 * ropes are listed with their totals as kept at the retirement.
 */
const props = defineProps<{ period: StatisticsPeriod }>()

const { t } = useI18n()
const { load, formatNumber, monthLabel, personName } = useStatistics()
const { formatDay } = useMaintenance()

const stats = ref<WinchStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)
const selected = ref<string[]>([])

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<WinchStatistics>('winch', props.period)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as WinchStatistics
  selected.value = stats.value?.incidentTypes.map(type => type.id) ?? []
  loading.value = false
}
watch(() => props.period, fetchData, { immediate: true })

const toggle = (id: string) => {
  selected.value = selected.value.includes(id) ? selected.value.filter(type => type !== id) : [...selected.value, id]
}

// the colour belongs to the type (its position among all types), not to its rank in the filter
const typeColor = (id: string) => (stats.value?.incidentTypes.findIndex(type => type.id === id) ?? 0) + 1
const sumSelected = (counts: Counts) => selected.value.reduce((sum, id) => sum + (counts[id] ?? 0), 0)
const incidentTotal = computed(() => stats.value ? sumSelected(stats.value.incidents) : 0)
const rate = (incidents: number, launches: number) => launches ? formatNumber(incidents * 100 / launches, 2) : '–'

const monthLabels = computed(() => stats.value?.months.map(month => monthLabel(month.month)) ?? [])
const incidentSeries = computed(() => (stats.value?.incidentTypes ?? [])
  .filter(type => selected.value.includes(type.id))
  .map(type => ({ label: type.name, data: stats.value!.months.map(month => month.incidents[type.id] ?? 0), color: typeColor(type.id) })))

type RopeRow = WinchStatistics['ropes'][number]
type DriverRow = WinchStatistics['drivers'][number]
const number = { class: { td: 'tabular-nums' } }

const ropeColumns = computed<TableColumn<RopeRow>[]>(() => [
  {
    id: 'rope', header: t('statistics.winch.rope'), meta: { cardTitle: true },
    cell: ({ row }) => row.original.retiredOn
      ? `${row.original.rope.name} (${t('statistics.winch.retiredOn', { date: formatDay(row.original.retiredOn) })})`
      : row.original.rope.active ? row.original.rope.name : `${row.original.rope.name} (${t('statistics.inactive')})`
  },
  { accessorKey: 'days', header: t('statistics.winch.days'), meta: number },
  { accessorKey: 'launches', header: t('statistics.winch.launches'), meta: number },
  { id: 'incidents', header: t('statistics.winch.incidents'), cell: ({ row }) => String(sumSelected(row.original.incidents)), meta: number },
  { id: 'rate', header: t('statistics.winch.rate'), cell: ({ row }) => rate(sumSelected(row.original.incidents), row.original.launches), meta: number }
])

// incidents of a retired rope of the selected types; a type deleted meanwhile always counts
const retiredIncidents = (rope: WinchRetiredRope) => rope.incidents.filter(row => !row.typeId || selected.value.includes(row.typeId))
const retiredIncidentTotal = (rope: WinchRetiredRope) => retiredIncidents(rope).reduce((sum, row) => sum + row.incidents, 0)

const retiredColumns = computed<TableColumn<WinchRetiredRope>[]>(() => [
  { accessorKey: 'name', header: t('statistics.winch.rope'), meta: { cardTitle: true } },
  {
    id: 'used', header: t('statistics.winch.usedPeriod'),
    cell: ({ row }) => `${row.original.usedFrom ? formatDay(row.original.usedFrom) : '?'} – ${formatDay(row.original.usedTo)}`
  },
  { accessorKey: 'days', header: t('statistics.winch.days'), meta: number },
  { accessorKey: 'launches', header: t('statistics.winch.launches'), meta: number },
  { id: 'incidents', header: t('statistics.winch.incidents'), cell: ({ row }) => String(retiredIncidentTotal(row.original)), meta: number },
  {
    id: 'byType', header: t('statistics.winch.incidentsByType'),
    cell: ({ row }) => retiredIncidents(row.original).map(entry => `${entry.typeName} ${entry.incidents}`).join(' · ') || '–'
  },
  { id: 'rate', header: t('statistics.winch.rate'), cell: ({ row }) => rate(retiredIncidentTotal(row.original), row.original.launches), meta: number },
  {
    id: 'retired', header: t('statistics.winch.retiredBy'),
    cell: ({ row }) => [personName(row.original.retiredBy), row.original.comment].filter(Boolean).join(': ')
  }
])

const driverColumns = computed<TableColumn<DriverRow>[]>(() => [
  { id: 'driver', header: t('statistics.winch.driver'), cell: ({ row }) => personName(row.original.driver), meta: { cardTitle: true } },
  { accessorKey: 'days', header: t('statistics.winch.days'), meta: number },
  { accessorKey: 'launches', header: t('statistics.winch.launchesOfDays'), meta: number },
  { id: 'incidents', header: t('statistics.winch.incidentsRecorded'), cell: ({ row }) => String(sumSelected(row.original.incidents)), meta: number }
])
</script>
