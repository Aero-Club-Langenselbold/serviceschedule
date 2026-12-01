<template>
  <div class="space-y-4" data-statistics-section="defects">
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="defects-reported" :label="$t('statistics.defects.reported')" :value="formatNumber(stats.reported)" />
        <StatisticsTile id="defects-resolved" :label="$t('statistics.defects.resolved')" :value="formatNumber(stats.resolved)" :hint="$t('statistics.defects.rejectedCount', { count: stats.rejected })" />
        <StatisticsTile id="defects-resolution" :label="$t('statistics.defects.averageResolution')" :value="formatHours(stats.averageResolutionHours)" :hint="$t('statistics.defects.averageResolutionHint')" />
        <StatisticsTile id="defects-sign-off" :label="$t('statistics.defects.averageSignOff')" :value="formatHours(stats.averageSignOffHours)" :hint="$t('statistics.defects.signedCount', { count: stats.signed })" />
      </div>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="defect-months" :title="$t('statistics.defects.perMonth')">
          <StatisticsChart
            :title="$t('statistics.defects.perMonth')" :labels="stats.months.map(month => monthLabel(month.month))" :series="[
              { label: $t('statistics.defects.reported'), data: stats.months.map(month => month.counts.REPORTED ?? 0), color: 1 },
              { label: $t('statistics.defects.resolved'), data: stats.months.map(month => month.counts.RESOLVED ?? 0), color: 3 }
            ]"
          />
        </StatisticsCard>
        <StatisticsCard id="defect-priorities" :title="$t('statistics.defects.perPriority')">
          <DataTable :data="priorityRows" :columns="priorityColumns" />
        </StatisticsCard>
      </div>

      <StatisticsCard id="defect-aircraft" :title="$t('statistics.defects.perAircraft')">
        <DataTable :data="stats.aircraft" :columns="aircraftColumns" />
      </StatisticsCard>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="defect-open" :title="$t('statistics.defects.openNow', { count: stats.openNow })" :description="$t('statistics.defects.openDescription')">
          <StatisticsChart
            :title="$t('statistics.defects.openAge')" :height="200" :labels="ages.map(age => $t(`statistics.defects.ages.${age}`))"
            :series="[{ label: $t('statistics.defects.openNowShort'), data: ages.map(age => stats!.openAges[age] ?? 0), color: 2 }]"
          />
          <h4 class="mt-4 mb-2 text-sm font-medium text-highlighted">{{ $t('statistics.defects.oldestOpen') }}</h4>
          <DataTable :data="stats.oldestOpen" :columns="openColumns" />
        </StatisticsCard>
        <div class="space-y-4">
          <StatisticsCard id="defect-reporters" :title="$t('statistics.defects.reporters')">
            <StatisticsPeopleTable id="reporters" :rows="stats.reporters" :count-label="$t('statistics.defects.reported')" />
          </StatisticsCard>
          <StatisticsCard id="defect-resolvers" :title="$t('statistics.defects.resolvers')">
            <StatisticsPeopleTable id="resolvers" :rows="stats.resolvers" :count-label="$t('statistics.defects.resolved')" />
          </StatisticsCard>
        </div>
      </div>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { DefectStatistics, StatisticsPeriod } from '~/types/statistics'

/** Defect book: reported and resolved defects, time to resolve and to sign off, open defects by age. */
const props = defineProps<{ period: StatisticsPeriod }>()

const UButton = resolveComponent('UButton')
const { t } = useI18n()
const { load, formatNumber, formatHours, monthLabel } = useStatistics()
const priorities = ['HIGH', 'NORMAL', 'LOW', 'VERY_LOW'] as const
const ages = ['UNDER_7', 'UNDER_30', 'UNDER_90', 'OVER_90'] as const

const stats = ref<DefectStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<DefectStatistics>('defects', props.period)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as DefectStatistics
  loading.value = false
}
watch(() => props.period, fetchData, { immediate: true })

const number = { class: { td: 'tabular-nums' } }

type PriorityRow = { priority: string, reported: number, hours: number | null }
const priorityRows = computed<PriorityRow[]>(() => priorities.map(priority => ({
  priority, reported: stats.value?.reportedByPriority[priority] ?? 0, hours: stats.value?.resolutionHoursByPriority[priority] ?? null
})))
const priorityColumns = computed<TableColumn<PriorityRow>[]>(() => [
  { id: 'priority', header: t('statistics.defects.priority'), cell: ({ row }) => t(`maintenance.priority.${row.original.priority}`), meta: { cardTitle: true } },
  { accessorKey: 'reported', header: t('statistics.defects.reported'), meta: number },
  { id: 'hours', header: t('statistics.defects.averageResolution'), cell: ({ row }) => formatHours(row.original.hours), meta: number }
])

const aircraftColumns = computed<TableColumn<DefectStatistics['aircraft'][number]>[]>(() => [
  { accessorKey: 'label', header: t('statistics.aircraft'), meta: { cardTitle: true } },
  { accessorKey: 'reported', header: t('statistics.defects.reported'), meta: number },
  { accessorKey: 'resolved', header: t('statistics.defects.resolved'), meta: number },
  { id: 'hours', header: t('statistics.defects.averageResolution'), cell: ({ row }) => formatHours(row.original.averageResolutionHours), meta: number },
  { accessorKey: 'openNow', header: t('statistics.defects.openNowShort'), meta: number }
])

const openColumns = computed<TableColumn<DefectStatistics['oldestOpen'][number]>[]>(() => [
  { accessorKey: 'title', header: t('statistics.defects.defect'), meta: { cardTitle: true } },
  { accessorKey: 'label', header: t('statistics.aircraft') },
  { id: 'age', header: t('statistics.defects.age'), cell: ({ row }) => t('statistics.days', { value: formatNumber(row.original.ageDays) }), meta: number },
  {
    id: 'open', header: '',
    cell: ({ row }) => h(UButton, {
      to: `/maintenance/defects?defect=${row.original.id}`, color: 'neutral', variant: 'ghost', size: 'sm', icon: 'i-lucide-eye',
      'aria-label': t('statistics.defects.openDefect'), 'data-open-defect': row.original.id
    })
  }
])
</script>
