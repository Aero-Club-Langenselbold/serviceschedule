<template>
  <div class="space-y-4" data-statistics-section="alarm">
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="alarm-armings" :label="$t('statistics.alarm.armings')" :value="formatNumber(stats.armings)" />
        <StatisticsTile id="alarm-disarmings" :label="$t('statistics.alarm.disarmings')" :value="formatNumber(stats.disarmings)" />
        <StatisticsTile id="alarm-alarms" :label="$t('statistics.alarm.alarms')" :value="formatNumber(stats.alarms)" :hint="$t('statistics.alarm.sabotageFaults', { sabotage: stats.sabotages, faults: stats.faults })" />
        <StatisticsTile id="alarm-armed-time" :label="$t('statistics.alarm.armedTime')" :value="formatHours(stats.armedHours)" />
      </div>

      <StatisticsCard id="alarm-months" :title="$t('statistics.alarm.perMonth')" :description="$t('statistics.alarm.perMonthDescription')">
        <StatisticsChart
          :title="$t('statistics.alarm.perMonth')" :labels="stats.months.map(month => monthLabel(month.month))"
          :series="monthKeys.map((key, index) => ({ label: $t(`statistics.alarm.series.${key}`), data: stats!.months.map(month => month.counts[key] ?? 0), color: index + 1 }))"
        />
      </StatisticsCard>

      <StatisticsCard id="alarm-activity" :title="$t('statistics.alarm.activity')" :description="$t('statistics.alarm.activityDescription')">
        <StatisticsHeatmap :title="$t('statistics.alarm.activity')" :values="stats.activity" />
      </StatisticsCard>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="alarm-key-status" :title="$t('statistics.alarm.keyEvents', { count: stats.keyEvents })">
          <StatisticsChart
            v-if="stats.keyEvents" type="doughnut" :height="220" :title="$t('statistics.alarm.keyEvents', { count: stats.keyEvents })"
            :labels="statusKeys.map(status => $t(`statistics.alarm.status.${status}`))"
            :series="statusKeys.map((status, index) => ({ label: $t(`statistics.alarm.status.${status}`), data: statusKeys.map(key => stats!.keyEventsByStatus[key] ?? 0), color: index + 1 }))"
          />
          <DataTable class="mt-4" :data="statusRows" :columns="statusColumns" />
        </StatisticsCard>
        <StatisticsCard id="alarm-zones" :title="$t('statistics.alarm.zones')" :description="$t('statistics.alarm.zonesDescription')">
          <DataTable :data="zoneRows" :columns="zoneColumns" />
        </StatisticsCard>
      </div>

      <StatisticsCard id="alarm-keys" :title="$t('statistics.alarm.keys')" :description="$t('statistics.alarm.keysDescription')">
        <DataTable :data="stats.keys" :columns="keyColumns" />
      </StatisticsCard>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { AlarmStatistics, StatisticsPeriod } from '~/types/statistics'

/** Alarm system: armings/disarmings, alarms, time armed, key events by status and key, activity by weekday and hour. */
const props = defineProps<{ period: StatisticsPeriod }>()

const { t } = useI18n()
const { load, formatNumber, formatHours, monthLabel } = useStatistics()
const { formatWhen } = useMaintenance()
const monthKeys = ['ARMED', 'DISARMED', 'ALARM', 'KEY'] as const
const statusKeys = ['AUTHORIZED_KEY', 'UNAUTHORIZED_KEY', 'UNKNOWN_KEY', 'NOT_IMPLEMENTED'] as const

const stats = ref<AlarmStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<AlarmStatistics>('alarm', props.period)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as AlarmStatistics
  loading.value = false
}
watch(() => props.period, fetchData, { immediate: true })

const number = { class: { td: 'tabular-nums' } }

type CountRow = { name: string, count: number }
const statusRows = computed<CountRow[]>(() => statusKeys.map(status => ({ name: t(`statistics.alarm.status.${status}`), count: stats.value?.keyEventsByStatus[status] ?? 0 })))
const statusColumns = computed<TableColumn<CountRow>[]>(() => [
  { accessorKey: 'name', header: t('statistics.alarm.statusName'), meta: { cardTitle: true } },
  { accessorKey: 'count', header: t('statistics.count'), meta: number }
])
const zoneRows = computed<CountRow[]>(() => Object.entries(stats.value?.zoneAlarms ?? {})
  .map(([zone, count]) => ({ name: t('statistics.alarm.zone', { number: zone.replace('zone', '') }), count })))
const zoneColumns = computed<TableColumn<CountRow>[]>(() => [
  { accessorKey: 'name', header: t('statistics.alarm.zoneName'), meta: { cardTitle: true } },
  { accessorKey: 'count', header: t('statistics.alarm.triggered'), meta: number }
])

const keyColumns = computed<TableColumn<AlarmStatistics['keys'][number]>[]>(() => [
  { accessorKey: 'key', header: t('statistics.alarm.key'), meta: { cardTitle: true, class: { td: 'font-mono' } } },
  { accessorKey: 'total', header: t('statistics.count'), meta: number },
  ...statusKeys.slice(0, 3).map(status => ({
    id: status, header: t(`statistics.alarm.status.${status}`), cell: ({ row }: { row: { original: AlarmStatistics['keys'][number] } }) => String(row.original.byStatus[status] ?? 0), meta: number
  })),
  { id: 'lastUsed', header: t('statistics.alarm.lastUsed'), cell: ({ row }) => formatWhen(row.original.lastUsed) }
])
</script>
