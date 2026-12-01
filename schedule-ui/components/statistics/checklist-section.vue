<template>
  <div class="space-y-4" data-statistics-section="checklists">
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="checklists-completed" :label="$t('statistics.checklists.completed')" :value="formatNumber(stats.completed)" :hint="$t('statistics.checklists.ofTotal', { total: stats.total })" />
        <StatisticsTile id="checklists-approved" :label="$t('statistics.checklists.approved')" :value="formatNumber(stats.approved)" />
        <StatisticsTile id="checklists-in-progress" :label="$t('statistics.checklists.inProgress')" :value="formatNumber(stats.inProgress)" />
        <StatisticsTile id="checklists-approval-time" :label="$t('statistics.checklists.approvalTime')" :value="formatHours(stats.averageApprovalHours)" />
      </div>

      <StatisticsCard id="checklist-months" :title="$t('statistics.checklists.perMonth')">
        <StatisticsChart
          :title="$t('statistics.checklists.perMonth')" :labels="stats.months.map(month => monthLabel(month.month))"
          :series="kinds.map((kind, index) => ({ label: $t(`statistics.checklists.kinds.${kind}`), data: stats!.months.map(month => month.counts[kind] ?? 0), color: index + 1 }))"
        />
      </StatisticsCard>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="checklist-aircraft" :title="$t('statistics.checklists.perAircraft')">
          <DataTable :data="stats.aircraft" :columns="aircraftColumns" />
        </StatisticsCard>
        <StatisticsCard id="checklist-people" :title="$t('statistics.checklists.perPerson')" :description="$t('statistics.checklists.perPersonDescription')">
          <DataTable :data="stats.people" :columns="peopleColumns" />
        </StatisticsCard>
      </div>

      <StatisticsCard id="checklist-not-ok" :title="$t('statistics.checklists.notOk')" :description="$t('statistics.checklists.notOkDescription')">
        <DataTable :data="stats.notOkItems" :columns="notOkColumns" />
      </StatisticsCard>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { ChecklistStatistics, StatisticsPeriod } from '~/types/statistics'

/** Operations checklists worked off (submitted or approved) per aircraft, person and month, and the items found not fine. */
const props = defineProps<{ period: StatisticsPeriod }>()

const { t } = useI18n()
const { load, formatNumber, formatHours, monthLabel, personName } = useStatistics()
const kinds = ['START', 'END'] as const

const stats = ref<ChecklistStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<ChecklistStatistics>('checklists', props.period)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as ChecklistStatistics
  loading.value = false
}
watch(() => props.period, fetchData, { immediate: true })

const number = { class: { td: 'tabular-nums' } }

const aircraftColumns = computed<TableColumn<ChecklistStatistics['aircraft'][number]>[]>(() => [
  { accessorKey: 'label', header: t('statistics.aircraft'), meta: { cardTitle: true } },
  { accessorKey: 'startCompleted', header: t('statistics.checklists.kinds.START'), meta: number },
  { accessorKey: 'endCompleted', header: t('statistics.checklists.kinds.END'), meta: number },
  { accessorKey: 'total', header: t('statistics.checklists.total'), meta: number },
  { accessorKey: 'notOkItems', header: t('statistics.checklists.notOkItems'), meta: number }
])

const peopleColumns = computed<TableColumn<ChecklistStatistics['people'][number]>[]>(() => [
  { id: 'person', header: t('statistics.person'), cell: ({ row }) => personName(row.original.person), meta: { cardTitle: true } },
  { accessorKey: 'started', header: t('statistics.checklists.started'), meta: number },
  { accessorKey: 'checkedItems', header: t('statistics.checklists.checkedItems'), meta: number },
  { accessorKey: 'submitted', header: t('statistics.checklists.submitted'), meta: number },
  { accessorKey: 'approved', header: t('statistics.checklists.approved'), meta: number }
])

const notOkColumns = computed<TableColumn<ChecklistStatistics['notOkItems'][number]>[]>(() => [
  { accessorKey: 'text', header: t('statistics.checklists.item'), meta: { cardTitle: true } },
  { accessorKey: 'label', header: t('statistics.aircraft') },
  { accessorKey: 'count', header: t('statistics.checklists.times'), meta: number }
])
</script>
