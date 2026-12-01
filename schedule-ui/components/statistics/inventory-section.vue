<template>
  <div class="space-y-4" data-statistics-section="inventory">
    <Spinner v-if="loading" />
    <UAlert v-else-if="failed" color="error" variant="subtle" icon="i-lucide-circle-alert" :title="$t('statistics.loadError')" />
    <template v-else-if="stats">
      <div class="grid grid-cols-2 gap-3 md:grid-cols-4">
        <StatisticsTile id="inventory-items" :label="$t('statistics.inventory.items')" :value="formatNumber(stats.items)" />
        <StatisticsTile v-for="status in statuses" :id="`inventory-${status}`" :key="status" :label="$t(`maintenance.inventory.status.${status}`)" :value="formatNumber(stats.byStatus[status] ?? 0)" :hint="$t('statistics.inventory.now')" />
      </div>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="inventory-consumption" :title="$t('statistics.inventory.consumption')" :description="$t('statistics.inventory.consumptionDescription')">
          <StatisticsChart
            v-if="topConsumption.length" class="mb-4" horizontal :title="$t('statistics.inventory.consumption')" :labels="topConsumption.map(row => row.name)"
            :series="[{ label: $t('statistics.inventory.consumed'), data: topConsumption.map(row => row.consumed), color: 1 }]"
          />
          <DataTable :data="stats.consumption" :columns="consumptionColumns" />
        </StatisticsCard>
        <StatisticsCard id="inventory-shortages" :title="$t('statistics.inventory.shortages')" :description="$t('statistics.inventory.shortagesDescription')">
          <template #actions>
            <UButton to="/maintenance/inventory" color="neutral" variant="outline" size="sm" icon="i-lucide-package">{{ $t('statistics.inventory.open') }}</UButton>
          </template>
          <DataTable :data="stats.shortages" :columns="shortageColumns" />
        </StatisticsCard>
      </div>

      <div class="grid gap-4 lg:grid-cols-2">
        <StatisticsCard id="inventory-months" :title="$t('statistics.inventory.consumedPerMonth')">
          <StatisticsChart
            :title="$t('statistics.inventory.consumedPerMonth')" :labels="stats.months.map(month => monthLabel(month.month))"
            :series="[{ label: $t('statistics.inventory.consumed'), data: stats.months.map(month => month.counts.CONSUMED ?? 0), color: 1 }]"
          />
        </StatisticsCard>
        <StatisticsCard id="inventory-counters" :title="$t('statistics.inventory.counters')">
          <StatisticsPeopleTable id="counters" :rows="stats.counters" :count-label="$t('statistics.inventory.counts')" />
        </StatisticsCard>
      </div>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { InventoryStatistics, StatisticsPeriod } from '~/types/statistics'

/** Inventory: the stock as it is now and what was consumed, restocked and counted in the period. */
const props = defineProps<{ period: StatisticsPeriod }>()

const { t } = useI18n()
const { load, formatNumber, monthLabel } = useStatistics()
const { formatStock } = useMaintenance()
const statuses = ['OK', 'LOW', 'EMPTY'] as const

const stats = ref<InventoryStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)

const fetchData = async () => {
  loading.value = true
  const { data, error } = await load<InventoryStatistics>('inventory', props.period)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as InventoryStatistics
  loading.value = false
}
watch(() => props.period, fetchData, { immediate: true })

const topConsumption = computed(() => (stats.value?.consumption ?? []).filter(row => row.consumed > 0).slice(0, 10))
const number = { class: { td: 'tabular-nums' } }
const withUnit = (value: number, unit: string | null) => unit ? `${formatNumber(value)} ${unit}` : formatNumber(value)

const consumptionColumns = computed<TableColumn<InventoryStatistics['consumption'][number]>[]>(() => [
  { accessorKey: 'name', header: t('statistics.inventory.item'), meta: { cardTitle: true } },
  { id: 'consumed', header: t('statistics.inventory.consumed'), cell: ({ row }) => withUnit(row.original.consumed, row.original.unit), meta: number },
  { id: 'logbook', header: t('statistics.inventory.byLogbook'), cell: ({ row }) => withUnit(row.original.consumedByLogbook, row.original.unit), meta: number },
  { id: 'restocked', header: t('statistics.inventory.restocked'), cell: ({ row }) => withUnit(row.original.restocked, row.original.unit), meta: number }
])

const shortageColumns = computed<TableColumn<InventoryStatistics['shortages'][number]>[]>(() => [
  { accessorKey: 'name', header: t('statistics.inventory.item'), meta: { cardTitle: true } },
  { id: 'stock', header: t('statistics.inventory.stock'), cell: ({ row }) => formatStock(row.original), meta: number },
  { id: 'status', header: t('statistics.inventory.status'), cell: ({ row }) => t(`maintenance.inventory.status.${row.original.status}`) }
])
</script>
