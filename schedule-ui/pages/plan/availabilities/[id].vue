<template>
  <AppPage
    :title="$t('availabilities.list')"
    :description="$t('availabilities.matrixHint')"
    back="/plan/list"
    :back-label="$t('plan.backToList')"
    :error-message="errorMessage"
    :success-message="successMessage"
    width="full"
  >
    <template #actions>
      <UModal :title="$t('plan.legend.title')">
        <template #actions>
          <HelpButton topic="schedules/matrix#legend" dialog />
        </template>
        <UButton color="neutral" variant="outline" icon="i-lucide-info">
          {{ $t('plan.legend.button') }}
        </UButton>

        <template #body>
          <ul class="grid gap-3 sm:grid-cols-2">
            <li v-for="entry in legend" :key="entry.text" class="flex items-center gap-3 text-sm">
              <UButton :color="entry.color" :variant="entry.variant" :icon="entry.icon" tabindex="-1" aria-hidden="true" class="pointer-events-none" />
              <span>{{ entry.text }}</span>
            </li>
          </ul>
        </template>
      </UModal>
      <UButton v-if="!closed" icon="i-lucide-save" @click="savePreferences" :loading="saving">
        {{ $t('availabilities.save') }}
      </UButton>
    </template>

    <UAlert v-if="closed" color="neutral" variant="subtle" icon="i-lucide-lock" :description="$t('plan.closedHint')" class="mb-4" data-plan-closed />

    <div class="mb-4 flex flex-wrap gap-x-5 gap-y-3 rounded-xl border border-default bg-default p-4">
      <UCheckbox :label="$t('availabilities.selectAll')" :model-value="allServicesSelected" data-select-all @update:model-value="toggleSelectAll" />
      <UCheckbox
        v-for="service in services" :key="service.id" :label="service.servicename" :model-value="selectedServiceIds.has(service.id)"
        :data-service-filter="service.id" @update:model-value="(checked: boolean | 'indeterminate') => toggleService(service.id, checked === true)"
      />
    </div>

    <Spinner v-if="loading" />

    <p v-else-if="participants.length === 0" class="rounded-xl border border-default bg-default p-4 text-sm text-muted" data-matrix-empty>
      {{ $t('availabilities.empty') }}
    </p>

    <!-- The matrix stays a table on every device: it scrolls sideways next to a pinned date column. -->
    <UTable v-else sticky :data="rows" :columns="columns" :ui="{ root: 'max-h-[70dvh] rounded-xl border border-default bg-default', td: 'p-2', th: 'p-2 align-bottom' }" />
  </AppPage>
</template>

<script lang="ts" setup>
/**
 * Availability matrix of a plan for schedule administrators: one column per member on the plans (at least one service),
 * one row per date. Loaded in one compact request (GET /plan/availabilities/{id}); the cells are plain buttons and the
 * answers are looked up by id, so large plans with many answers stay quick.
 */
import type { TableColumn } from '@nuxt/ui'
import type { AvailabilityMatrix } from '~/types/availabilityMatrix'
import type { Service } from '~/types/service'

type State = 'yes' | 'no' | 'please'
type Cell = { state: State, requestedServiceId: string | null }
type Member = AvailabilityMatrix['participants'][number]
type Row = { date: string } & Record<string, Cell | string>

const UCheckbox = resolveComponent('UCheckbox')
const UIcon = resolveComponent('UIcon')
const { t, locale } = useI18n()

const route = useRoute()
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const id = route.params.id as string
const loading = ref(true)
const saving = ref(false)
// the plan is closed: the answers are only read
const closed = ref(false)

const participants = shallowRef<Member[]>([])
const services = ref<Service[]>([])
const rows = ref<Row[]>([])
// members who saved their answers (solid cells, the column toggle is locked) and members changed here
const saved = ref(new Set<string>())
const edited = ref(new Set<string>())

const selectedServiceIds = ref(new Set<string>())
const allServicesSelected = computed(() => services.value.length > 0 && services.value.every(service => selectedServiceIds.value.has(service.id)))

const toggleSelectAll = (checked: boolean | 'indeterminate') => {
  selectedServiceIds.value = new Set(checked === true ? services.value.map(service => service.id) : [])
}

const toggleService = (serviceId: string, checked: boolean) => {
  const next = new Set(selectedServiceIds.value)
  if (checked) {
    next.add(serviceId)
  } else {
    next.delete(serviceId)
  }
  selectedServiceIds.value = next
}

// members having one of the chosen services
const visibleParticipants = computed(() => participants.value.filter(member => member.serviceIds.some(serviceId => selectedServiceIds.value.has(serviceId))))

const legend = computed(() => [
  { color: 'error', variant: 'subtle', icon: 'i-lucide-thumbs-down', text: t('plan.legend.open.unavailable') },
  { color: 'error', variant: 'solid', icon: 'i-lucide-thumbs-down', text: t('plan.legend.set.unavailable') },
  { color: 'primary', variant: 'subtle', icon: 'i-lucide-thumbs-up', text: t('plan.legend.open.available') },
  { color: 'primary', variant: 'solid', icon: 'i-lucide-thumbs-up', text: t('plan.legend.set.available') },
  { color: 'secondary', variant: 'subtle', icon: 'i-lucide-star', text: t('plan.legend.open.requested') },
  { color: 'secondary', variant: 'solid', icon: 'i-lucide-star', text: t('plan.legend.set.requested') }
] as const)

const NEXT_STATE: Record<State, State> = { yes: 'no', no: 'please', please: 'yes' }
const ICONS: Record<State, string> = { yes: 'i-lucide-thumbs-up', no: 'i-lucide-thumbs-down', please: 'i-lucide-star' }
// the look of UButton (solid = saved, subtle = open) without one component per cell
const CELL_CLASSES: Record<State, { solid: string, subtle: string }> = {
  yes: { solid: 'bg-primary text-inverted', subtle: 'bg-primary/10 text-primary ring ring-inset ring-primary/25' },
  no: { solid: 'bg-error text-inverted', subtle: 'bg-error/10 text-error ring ring-inset ring-error/25' },
  please: { solid: 'bg-secondary text-inverted', subtle: 'bg-secondary/10 text-secondary ring ring-inset ring-secondary/25' }
}

const cellOf = (row: Row, memberId: string) => row[memberId] as Cell

const toggleCell = (row: Row, memberId: string) => {
  const cell = cellOf(row, memberId)
  cell.state = NEXT_STATE[cell.state]
  edited.value.add(memberId)
}

const toggleColumn = (memberId: string, checked: boolean) => {
  rows.value.forEach((row) => {
    cellOf(row, memberId).state = checked ? 'yes' : 'no'
  })
  edited.value.add(memberId)
}

const formatDate = (date: string, options: Intl.DateTimeFormatOptions) => formatDay(date, locale.value, options)

const columns = computed<TableColumn<Row>[]>(() => [
  {
    accessorKey: 'date',
    header: '',
    meta: {
      class: {
        th: 'sticky left-0 z-10 bg-default',
        td: 'sticky left-0 z-10 bg-default font-medium text-highlighted whitespace-nowrap'
      }
    },
    cell: ({ row }) => formatDate(row.original.date, { weekday: 'short', year: '2-digit', month: '2-digit', day: '2-digit' })
  },
  ...visibleParticipants.value.map((member): TableColumn<Row> => {
    const name = `${member.lastname}, ${member.firstname}`
    return {
      id: member.id,
      header: () => h('div', { class: 'flex h-44 flex-col items-center justify-end gap-2', 'data-member-column': member.id }, [
        h('div', { class: 'rotate whitespace-nowrap font-medium text-default' }, [h('span', {}, name)]),
        h(UCheckbox, {
          'aria-label': name,
          defaultValue: member.defaultAvailability === 'AVAILABLE',
          disabled: closed.value || saved.value.has(member.id),
          'onUpdate:modelValue': (value: boolean | 'indeterminate') => toggleColumn(member.id, value === true)
        })
      ]),
      cell: ({ row }) => {
        const cell = cellOf(row.original, member.id)
        const solid = saved.value.has(member.id)
        return h('button', {
          type: 'button',
          disabled: closed.value,
          class: ['inline-flex size-8 items-center justify-center rounded-md transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary',
            CELL_CLASSES[cell.state][solid ? 'solid' : 'subtle']],
          'aria-label': `${name} – ${formatDate(row.original.date, {})}: ${t(`availabilities.${cell.state}`)}`,
          'data-cell': `${member.id}:${cell.state}`,
          onClick: () => toggleCell(row.original, member.id)
        }, [h(UIcon, { name: ICONS[cell.state], class: 'size-5' })])
      }
    }
  })
])

const fetchData = async () => {
  errorMessage.value = null
  loading.value = true

  try {
    const [matrixResponse, serviceResponse] = await Promise.all([
      useAPI<AvailabilityMatrix>(`/plan/availabilities/${id}`, { method: 'GET' }),
      useAPI<Service[]>('/service/list', { method: 'GET' })
    ])
    const matrix = matrixResponse.data.value
    if (matrixResponse.error.value || serviceResponse.error.value || !matrix) {
      errorMessage.value = t('availabilities.loadError')
      return
    }
    services.value = serviceResponse.data.value ?? []
    selectedServiceIds.value = new Set(services.value.map(service => service.id))
    participants.value = matrix.participants
    closed.value = matrix.closed

    // answers by member and day, looked up once per cell
    const answers = new Map<string, Map<string, string | null>>()
    matrix.availabilities.forEach((answer) => {
      if (!answers.has(answer.participantId)) {
        answers.set(answer.participantId, new Map())
      }
      answers.get(answer.participantId)!.set(answer.date, answer.requestedServiceId)
    })
    saved.value = new Set(answers.keys())
    edited.value = new Set(answers.keys())

    rows.value = matrix.dates.map((date) => {
      const row: Row = { date }
      matrix.participants.forEach((member) => {
        const memberAnswers = answers.get(member.id)
        let state: State
        let requestedServiceId: string | null = null
        if (memberAnswers) {
          // answered: only the saved dates are available
          state = memberAnswers.has(date) ? (memberAnswers.get(date) ? 'please' : 'yes') : 'no'
          requestedServiceId = memberAnswers.get(date) ?? null
        } else {
          state = member.defaultAvailability === 'AVAILABLE' ? 'yes' : 'no'
        }
        row[member.id] = { state, requestedServiceId }
      })
      return row
    })
  } finally {
    loading.value = false
  }
}

const savePreferences = async () => {
  errorMessage.value = null
  successMessage.value = null
  saving.value = true

  try {
    // every date a changed (or already answered) member is available on
    const payload = participants.value.filter(member => edited.value.has(member.id)).flatMap(member => rows.value.flatMap((row) => {
      const cell = cellOf(row, member.id)
      if (cell.state === 'no') {
        return []
      }
      return [{
        date: row.date,
        requestedService: cell.state === 'please' && cell.requestedServiceId ? { id: cell.requestedServiceId } : null,
        participant: { id: member.id },
        plan: { id }
      }]
    }))

    const { error } = await useAPI('/plan/participantAvailability/save/' + id, { method: 'POST', body: payload })
    if (error.value) {
      errorMessage.value = t('availabilities.saveError')
      return
    }
    await fetchData()
    successMessage.value = t('availabilities.success')
  } finally {
    saving.value = false
  }
}

onMounted(() => {
  fetchData()
})

definePageMeta({
  help: 'schedules/matrix',
  modules: ['SCHEDULE'],
  middleware: ['authenticated', 'schedule-admin']
})
</script>
