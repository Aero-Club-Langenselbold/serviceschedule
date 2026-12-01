<template>
  <div class="space-y-4" data-statistics-section="schedule">
    <USwitch v-model="publishedOnly" :label="$t('statistics.schedule.publishedOnly')" data-published-only />
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="schedule-entries" :label="$t('statistics.schedule.entries')" :value="formatNumber(stats.entries)" />
        <StatisticsTile id="schedule-active" :label="$t('statistics.schedule.activeParticipants')" :value="formatNumber(stats.activeParticipants)" />
        <StatisticsTile id="schedule-average" :label="$t('statistics.schedule.average')" :value="formatNumber(stats.averagePerActiveParticipant)" :hint="$t('statistics.schedule.averageHint')" />
        <StatisticsTile id="schedule-missing" :label="$t('statistics.schedule.missing')" :value="formatNumber(missing)" :hint="$t('statistics.schedule.missingHint')" />
      </div>

      <StatisticsCard id="schedule-participants-chart" :title="$t('statistics.schedule.perParticipant')" :description="$t('statistics.schedule.perParticipantDescription')">
        <StatisticsChart
          v-if="withServices.length" horizontal stacked :title="$t('statistics.schedule.perParticipant')" :labels="withServices.map(row => row.name ?? $t('common.unknownUser'))"
          :series="serviceSeries(service => withServices.map(row => row.services[service] ?? 0))"
        />
        <p v-else class="text-sm text-muted">{{ $t('common.empty') }}</p>
      </StatisticsCard>

      <StatisticsCard id="schedule-participants" :title="$t('statistics.schedule.table')">
        <DataTable :data="stats.participants" :columns="participantColumns" />
      </StatisticsCard>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="schedule-months" :title="$t('statistics.schedule.perMonth')">
          <StatisticsChart
            stacked :title="$t('statistics.schedule.perMonth')" :labels="stats.months.map(month => monthLabel(month.month))"
            :series="serviceSeries(service => stats!.months.map(month => month.counts[service] ?? 0))"
          />
        </StatisticsCard>
        <StatisticsCard id="schedule-weekdays" :title="$t('statistics.schedule.perWeekday')">
          <StatisticsChart
            stacked :title="$t('statistics.schedule.perWeekday')" :labels="stats.weekdays.map(day => weekdayLabel(Number(day.month)))"
            :series="serviceSeries(service => stats!.weekdays.map(day => day.counts[service] ?? 0))"
          />
        </StatisticsCard>
      </div>

      <StatisticsCard id="schedule-plans" :title="$t('statistics.schedule.plans')" :description="$t('statistics.schedule.plansDescription')">
        <DataTable :data="stats.plans" :columns="planColumns" />
      </StatisticsCard>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { ScheduleParticipantRow, ScheduleStatistics, StatisticsPeriod } from '~/types/statistics'

/** Across all service plans: who did which services how often, by month and weekday, and places left empty per plan. */
const props = defineProps<{ period: StatisticsPeriod }>()

const UBadge = resolveComponent('UBadge')
const { t } = useI18n()
const { load, formatNumber, monthLabel, weekdayLabel } = useStatistics()
const { formatDay } = useMaintenance()

const stats = ref<ScheduleStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)
const publishedOnly = ref(true)

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<ScheduleStatistics>('schedule', props.period, { publishedOnly: String(publishedOnly.value) })
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as ScheduleStatistics
  loading.value = false
}
watch([() => props.period, publishedOnly], fetchData, { immediate: true })

const withServices = computed(() => (stats.value?.participants ?? []).filter(row => row.total > 0))
const missing = computed(() => (stats.value?.plans ?? []).reduce((sum, plan) => sum + plan.missing, 0))

// one series per service, coloured by the position of the service
const serviceSeries = (values: (serviceId: string) => number[]) => (stats.value?.services ?? [])
  .map((service, index) => ({ label: service.name, data: values(service.id), color: index + 1 }))

const number = { class: { td: 'tabular-nums' } }

const participantColumns = computed<TableColumn<ScheduleParticipantRow>[]>(() => [
  {
    id: 'name', header: t('statistics.schedule.participant'), meta: { cardTitle: true },
    cell: ({ row }) => h('span', { class: 'inline-flex flex-wrap items-center gap-1' }, [
      row.original.name ?? t('common.unknownUser'),
      row.original.removed ? h(UBadge, { color: 'neutral', variant: 'subtle', size: 'sm' }, () => t('statistics.schedule.removed')) : null,
      !row.original.removed && !row.original.active ? h(UBadge, { color: 'neutral', variant: 'subtle', size: 'sm' }, () => t('statistics.inactive')) : null
    ])
  },
  ...(stats.value?.services ?? []).map(service => ({
    id: `service-${service.id}`, header: service.name, meta: number,
    cell: ({ row }: { row: { original: ScheduleParticipantRow } }) => String(row.original.services[service.id] ?? 0)
  })),
  { accessorKey: 'total', header: t('statistics.schedule.total'), meta: { class: { td: 'tabular-nums font-medium text-highlighted' } } },
  {
    id: 'deviation', header: t('statistics.schedule.deviation'), meta: number,
    cell: ({ row }) => row.original.deviation === null ? '–' : `${row.original.deviation > 0 ? '+' : ''}${formatNumber(row.original.deviation)}`
  },
  { id: 'range', header: t('statistics.schedule.range'), cell: ({ row }) => row.original.first ? `${formatDay(row.original.first)} – ${formatDay(row.original.last)}` : '–' },
  { accessorKey: 'availabilities', header: t('statistics.schedule.availabilities'), meta: number }
])

const planColumns = computed<TableColumn<ScheduleStatistics['plans'][number]>[]>(() => [
  {
    id: 'name', header: t('statistics.schedule.plan'), meta: { cardTitle: true },
    cell: ({ row }) => h('span', { class: 'inline-flex flex-wrap items-center gap-1' }, [
      row.original.name,
      row.original.published ? null : h(UBadge, { color: 'warning', variant: 'subtle', size: 'sm' }, () => t('statistics.schedule.draft'))
    ])
  },
  { accessorKey: 'serviceDays', header: t('statistics.schedule.serviceDays'), meta: number },
  { accessorKey: 'required', header: t('statistics.schedule.required'), meta: number },
  { accessorKey: 'assigned', header: t('statistics.schedule.assigned'), meta: number },
  { accessorKey: 'missing', header: t('statistics.schedule.missing'), meta: number }
])
</script>
