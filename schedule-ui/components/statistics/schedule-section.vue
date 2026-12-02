<template>
  <div class="space-y-4" data-statistics-section="schedule">
    <div class="flex flex-wrap items-center gap-x-6 gap-y-3">
      <UTabs
        v-model="scope" :items="scopeItems" :content="false" variant="pill" size="sm" :aria-label="$t('statistics.schedule.scope')"
        :ui="{ root: 'w-auto', list: 'w-auto' }" data-schedule-scope
      />
      <USelect
        v-if="scope === 'plan' && planItems.length" v-model="planId" :items="planItems" class="w-full sm:w-80"
        :aria-label="$t('statistics.schedule.selectPlan')" data-schedule-plan
      />
      <USwitch v-if="scope === 'all'" v-model="publishedOnly" :label="$t('statistics.schedule.publishedOnly')" data-published-only />
    </div>
    <p v-if="scope === 'plan' && stats?.planId" class="text-sm text-muted" data-plan-range>
      {{ $t('statistics.schedule.planRange', { from: formatDay(stats.from), to: formatDay(stats.to) }) }}
    </p>
    <p v-if="scope === 'plan' && stats && !planItems.length" class="text-sm text-muted">{{ $t('statistics.schedule.noPlans') }}</p>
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
        <!-- long list: the header stays visible while scrolling inside the table -->
        <DataTable :data="stats.participants" :columns="participantColumns" sticky class="md:max-h-[70vh]" />
      </StatisticsCard>

      <StatisticsCard id="schedule-plans" :title="$t('statistics.schedule.plans')" :description="$t('statistics.schedule.plansDescription')">
        <DataTable :data="stats.plans" :columns="planColumns" />
      </StatisticsCard>
    </template>
  </div>
</template>

<script lang="ts" setup>
import type { TableColumn } from '@nuxt/ui'
import type { ScheduleParticipantRow, ScheduleStatistics, StatisticsPeriod } from '~/types/statistics'

/**
 * Service plans: who did which services how often and the places left empty per plan, either across all plans of the
 * period or for one plan over its whole range (the period does not apply then). The chosen plan lives in the URL (?plan=).
 */
const props = defineProps<{ period: StatisticsPeriod }>()

const UBadge = resolveComponent('UBadge')
const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const { load, formatNumber } = useStatistics()
const { formatDay } = useMaintenance()

type Scope = 'all' | 'plan'
const initialPlan = typeof route.query.plan === 'string' && route.query.plan ? route.query.plan : null

const stats = ref<ScheduleStatistics | null>(null)
const loading = ref(true)
const failed = ref(false)
const publishedOnly = ref(true)
const scope = ref<Scope>(initialPlan ? 'plan' : 'all')
const planId = ref<string | null>(initialPlan)
const planOptions = ref<ScheduleStatistics['planOptions']>([])

const scopeItems = computed(() => (['all', 'plan'] as const).map(value => ({ label: t(`statistics.schedule.scopes.${value}`), value })))
const planItems = computed(() => planOptions.value.map(plan => ({
  label: plan.published ? plan.name : `${plan.name} (${t('statistics.schedule.draft')})`,
  value: plan.id
})))

const fetchData = async () => {
  if (scope.value === 'plan' && !planId.value && planOptions.value.length) {
    planId.value = planOptions.value[0]!.id // the watch below loads it
    return
  }
  loading.value = true
  const extra: Record<string, string> = scope.value === 'plan' && planId.value
    ? { planId: planId.value }
    : { publishedOnly: String(publishedOnly.value) }
  const { data, error } = await load<ScheduleStatistics>('schedule', props.period, extra)
  failed.value = !!error.value
  stats.value = error.value ? null : data.value as ScheduleStatistics
  planOptions.value = stats.value?.planOptions ?? planOptions.value
  loading.value = false
  // without a plan chosen yet, the general answer brings the options: take the newest plan
  if (scope.value === 'plan' && !planId.value && planOptions.value.length) {
    planId.value = planOptions.value[0]!.id
  }
}
watch([() => props.period, publishedOnly, scope, planId], fetchData, { immediate: true })

watch([scope, planId], () => {
  const plan = scope.value === 'plan' ? planId.value ?? undefined : undefined
  if (route.query.plan !== plan) {
    router.replace({ query: { ...route.query, plan } })
  }
})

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
