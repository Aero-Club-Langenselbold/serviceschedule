<template>
  <div class="space-y-4" data-statistics-section="maintenance">
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="maintenance-workshop-days" :label="$t('statistics.maintenance.workshopDays')" :value="formatNumber(stats.totals.workshopDays)" :hint="$t('statistics.maintenance.visitsCount', { count: stats.totals.visits })" />
        <StatisticsTile id="maintenance-planned" :label="$t('statistics.maintenance.averagePlanned')" :value="formatDays(stats.totals.averagePlannedDays)" />
        <StatisticsTile id="maintenance-actual" :label="$t('statistics.maintenance.averageActual')" :value="formatDays(stats.totals.averageActualDays)" :hint="$t('statistics.maintenance.actualHint')" />
        <StatisticsTile id="maintenance-lead-time" :label="$t('statistics.maintenance.averageLeadTime')" :value="formatHours(stats.totals.averageTaskHours)" :hint="$t('statistics.maintenance.tasksDoneCount', { count: stats.totals.tasksDone })" />
      </div>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="maintenance-workshop-months" :title="$t('statistics.maintenance.workshopDaysPerMonth')">
          <StatisticsChart :title="$t('statistics.maintenance.workshopDaysPerMonth')" :labels="monthLabels" :series="[{ label: $t('statistics.maintenance.workshopDays'), data: monthValues('WORKSHOP_DAYS'), color: 1 }]" />
        </StatisticsCard>
        <StatisticsCard id="maintenance-work-months" :title="$t('statistics.maintenance.workPerMonth')">
          <StatisticsChart
            :title="$t('statistics.maintenance.workPerMonth')" :labels="monthLabels" :series="[
              { label: $t('statistics.maintenance.tasksDone'), data: monthValues('TASKS_DONE'), color: 1 },
              { label: $t('statistics.maintenance.kinds.MAINTENANCE'), data: monthValues('MAINTENANCE'), color: 2 },
              { label: $t('statistics.maintenance.kinds.REPAIR'), data: monthValues('REPAIR'), color: 3 }
            ]"
          />
        </StatisticsCard>
      </div>

      <StatisticsCard id="maintenance-aircraft" :title="$t('statistics.maintenance.perAircraft')" :description="$t('statistics.maintenance.perAircraftDescription')">
        <DataTable :data="stats.aircraft" :columns="aircraftColumns" />
      </StatisticsCard>

      <StatisticsCard id="maintenance-visits" :title="$t('statistics.maintenance.visits')" :description="$t('statistics.maintenance.visitsDescription')">
        <DataTable :data="stats.visits" :columns="visitColumns" />
      </StatisticsCard>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="maintenance-task-people" :title="$t('statistics.maintenance.tasksPerPerson')">
          <StatisticsPeopleTable id="tasks" :rows="stats.taskPeople" :count-label="$t('statistics.maintenance.tasksDone')" />
        </StatisticsCard>
        <StatisticsCard id="maintenance-logbook-people" :title="$t('statistics.maintenance.logbookPerPerson')">
          <StatisticsPeopleTable id="logbook" :rows="stats.logbookPeople" :count-label="$t('statistics.maintenance.logbookEntries')" />
        </StatisticsCard>
      </div>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { MaintenanceStatistics, StatisticsPeriod, WorkshopVisitRow } from '~/types/statistics'

/** Workshop stays (planned and actual), lead time of tasks and logbook entries per aircraft and month. */
const props = defineProps<{ period: StatisticsPeriod }>()

const UButton = resolveComponent('UButton')
const { t } = useI18n()
const { load, formatNumber, formatHours, formatDays, monthLabel } = useStatistics()
const { formatDay, formatPeriod } = useMaintenance()

const stats = ref<MaintenanceStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<MaintenanceStatistics>('maintenance', props.period)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as MaintenanceStatistics
  loading.value = false
}
watch(() => props.period, fetchData, { immediate: true })

const monthLabels = computed(() => stats.value?.months.map(month => monthLabel(month.month)) ?? [])
const monthValues = (key: string) => stats.value?.months.map(month => month.counts[key] ?? 0) ?? []

const number = { class: { td: 'tabular-nums' } }

const aircraftColumns = computed<TableColumn<MaintenanceStatistics['aircraft'][number]>[]>(() => [
  { accessorKey: 'label', header: t('statistics.aircraft'), meta: { cardTitle: true } },
  { accessorKey: 'visits', header: t('statistics.maintenance.visitCount'), meta: number },
  { accessorKey: 'workshopDays', header: t('statistics.maintenance.workshopDays'), meta: number },
  { id: 'planned', header: t('statistics.maintenance.averagePlanned'), cell: ({ row }) => formatDays(row.original.averagePlannedDays), meta: number },
  { id: 'actual', header: t('statistics.maintenance.averageActual'), cell: ({ row }) => formatDays(row.original.averageActualDays), meta: number },
  { accessorKey: 'tasksDone', header: t('statistics.maintenance.tasksDone'), meta: number },
  { id: 'leadTime', header: t('statistics.maintenance.averageLeadTime'), cell: ({ row }) => formatHours(row.original.averageTaskHours), meta: number },
  { accessorKey: 'logbookMaintenance', header: t('statistics.maintenance.kinds.MAINTENANCE'), meta: number },
  { accessorKey: 'logbookRepairs', header: t('statistics.maintenance.kinds.REPAIR'), meta: number }
])

const visitColumns = computed<TableColumn<WorkshopVisitRow>[]>(() => [
  { accessorKey: 'label', header: t('statistics.aircraft'), meta: { cardTitle: true } },
  { id: 'planned', header: t('statistics.maintenance.planned'), cell: ({ row }) => `${formatPeriod(row.original.startDate, row.original.endDate)} (${formatDays(row.original.plannedDays)})` },
  {
    id: 'actual', header: t('statistics.maintenance.actual'),
    cell: ({ row }) => {
      const visit = row.original
      if (visit.actualDays !== null) {
        return `${formatPeriod(visit.actualStart, visit.actualEnd)} (${formatDays(visit.actualDays)})`
      }
      return visit.actualStart ? t('statistics.maintenance.runningSince', { date: formatDay(visit.actualStart) }) : t('statistics.maintenance.notStarted')
    }
  },
  { id: 'tasks', header: t('statistics.maintenance.tasks'), cell: ({ row }) => `${row.original.doneCount} / ${row.original.taskCount}`, meta: number },
  {
    id: 'open', header: '',
    cell: ({ row }) => h(UButton, {
      to: `/maintenance/${row.original.aircraftId}?visit=${row.original.id}`, color: 'neutral', variant: 'ghost', size: 'sm',
      icon: 'i-lucide-square-kanban', 'aria-label': t('statistics.maintenance.openBoard')
    })
  }
])
</script>
