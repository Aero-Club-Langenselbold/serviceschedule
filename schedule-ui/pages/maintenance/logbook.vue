<template>
  <AppPage
    :title="$t('maintenance.logbook.title')" :description="$t('maintenance.logbook.description')"
    :back="equipmentPage" :back-label="equipmentLabel" :error-message="errorMessage" width="full"
  >
    <template #actions>
      <UButton icon="i-lucide-notebook-pen" :label="$t('maintenance.logbook.add')" data-add-entry @click="openForm(null)" />
    </template>

    <div class="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
      <USelect v-model="aircraftFilter" :items="aircraftItems" :aria-label="$t('maintenance.logbook.aircraft')" class="w-full sm:w-72" data-aircraft-filter />
      <div class="flex flex-wrap items-center gap-2" role="group" :aria-label="$t('maintenance.logbook.kind')">
        <UButton
          v-for="option in KIND_FILTERS" :key="option" size="sm" color="neutral"
          :variant="kindFilter === option ? 'solid' : 'outline'" :aria-pressed="kindFilter === option" :data-kind-filter="option"
          :label="option === ALL ? $t('maintenance.logbook.allKinds') : $t(`maintenance.logbook.kinds.${option}`)"
          @click="kindFilter = option"
        />
      </div>
    </div>

    <p v-if="loaded && !entries.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted" data-logbook-empty>
      {{ filtered ? $t('maintenance.logbook.emptyFilter') : $t('maintenance.logbook.empty') }}
    </p>
    <ul v-else class="space-y-3">
      <li v-for="entry in entries" :key="entry.id" :data-entry="entry.id">
        <button
          type="button"
          class="flex w-full flex-col gap-2 rounded-xl border border-default bg-default p-4 text-left transition-colors hover:border-primary focus-visible:outline-2 focus-visible:outline-primary"
          :class="entry.incompatibleMaterial ? 'border-warning' : ''" @click="openEntry(entry.id)"
        >
          <span class="flex flex-wrap items-center gap-2">
            <span class="text-sm font-medium text-muted">{{ formatDay(entry.date) }}</span>
            <span class="font-semibold text-highlighted [overflow-wrap:anywhere]">{{ logbookTitle(entry) }}</span>
            <UBadge :color="logbookKindColor(entry.kind)" :icon="logbookKindIcon(entry.kind)" variant="subtle" size="sm">{{ $t(`maintenance.logbook.kinds.${entry.kind}`) }}</UBadge>
            <UBadge v-if="entry.incompatibleMaterial" color="warning" icon="i-lucide-triangle-alert" variant="solid" size="sm" data-incompatible-material>
              {{ $t('maintenance.logbook.incompatibleMaterial') }}
            </UBadge>
          </span>
          <span v-if="entry.details" class="line-clamp-2 text-sm text-muted">{{ entry.details }}</span>
          <span class="flex flex-wrap gap-x-4 gap-y-1 text-xs text-muted">
            <span class="inline-flex items-center gap-1 font-medium text-default"><UIcon name="i-lucide-plane" class="size-3.5" />{{ entry.aircraftLabel ?? $t('maintenance.logbook.noAircraft') }}</span>
            <span class="inline-flex items-center gap-1"><UIcon name="i-lucide-users" class="size-3.5" />{{ entry.performers.map(person => person.name ?? $t('common.unknownUser')).join(', ') }}</span>
            <span v-if="entry.defects.length" class="inline-flex items-center gap-1"><UIcon name="i-lucide-triangle-alert" class="size-3.5" />{{ $t('maintenance.logbook.defectCount', entry.defects.length) }}</span>
            <span v-if="entry.materials.length" class="inline-flex items-center gap-1"><UIcon name="i-lucide-package" class="size-3.5" />{{ entry.materials.map(line => line.name).join(', ') }}</span>
            <span v-if="entry.photos.length" class="inline-flex items-center gap-1"><UIcon name="i-lucide-image" class="size-3.5" />{{ $t('maintenance.logbook.photoCount', entry.photos.length) }}</span>
          </span>
        </button>
      </li>
    </ul>
    <div v-if="total > PAGE_SIZE" class="mt-4 flex justify-center">
      <UPagination v-model:page="page" :sibling-count="1" :items-per-page="PAGE_SIZE" :total="total" />
    </div>

    <MaintenanceLogbookEntryDetail v-model:open="detailOpen" :entry-id="openEntryId" @changed="fetchEntries" @deleted="fetchEntries" @edit="editEntry" />
    <MaintenanceLogbookForm
      v-model:open="formOpen" :aircraft="aircraft" :entry="editedEntry" :aircraft-id="formAircraftId" :defect-id="formDefectId" @saved="onSaved"
    />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Aircraft, LogbookEntry, LogbookKind } from '~/types/maintenance'
import type { Page } from '~/types/page'
import { NO_SELECTION } from '~/composables/useMaintenance'

definePageMeta({
  help: 'maintenance/logbook',
  modules: ['MAINTENANCE', 'DEFECTS', 'CHECKLISTS', 'WINCH'],
  middleware: ['authenticated']
})

const ALL = 'ALL'
type KindFilter = LogbookKind | typeof ALL
const KIND_FILTERS: KindFilter[] = [ALL, 'MAINTENANCE', 'REPAIR', 'INCIDENT', 'WINCH_BOOK', 'FLIGHT_OPS', 'CHANGE']
const ALL_AIRCRAFT = 'all'
const PAGE_SIZE = 20

const route = useRoute()
const router = useRouter()
const { t } = useI18n()
const { to: equipmentPage, label: equipmentLabel } = useEquipmentPage()
const toast = useToast()
const { formatDay, groupedAircraftItems, logbookKindColor, logbookKindIcon, logbookTitle } = useMaintenance()

const entries = ref<LogbookEntry[]>([])
const total = ref(0)
const aircraft = ref<Aircraft[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)

// Filters, page and the open entry live in the URL, so the defect book and the board link to exactly this view.
const queryValue = (key: string) => (typeof route.query[key] === 'string' ? route.query[key] as string : undefined)
const setQuery = (values: Record<string, string | undefined>) => router.replace({ query: { ...route.query, ...values } })

const aircraftFilter = computed({
  get: () => queryValue('aircraft') ?? ALL_AIRCRAFT,
  set: (value: string) => setQuery({ aircraft: value === ALL_AIRCRAFT ? undefined : value, page: undefined })
})
const kindFilter = computed({
  get: () => KIND_FILTERS.find(option => option === queryValue('kind')) ?? ALL,
  set: (value: KindFilter) => setQuery({ kind: value === ALL ? undefined : value, page: undefined })
})
const page = computed({
  get: () => Math.max(1, Number(queryValue('page')) || 1),
  set: (value: number) => setQuery({ page: value > 1 ? String(value) : undefined })
})
const filtered = computed(() => aircraftFilter.value !== ALL_AIRCRAFT || kindFilter.value !== ALL)

const aircraftItems = computed(() => [
  // NO_SELECTION: the entries without equipment (backend filter aircraftId=none)
  [{ label: t('maintenance.defects.allAircraft'), value: ALL_AIRCRAFT }, { label: t('maintenance.logbook.noAircraft'), value: NO_SELECTION }],
  ...groupedAircraftItems(aircraft.value, item => ({ label: `${item.registration} · ${item.type}`, value: item.id }))
])

const fetchEntries = async () => {
  const params = new URLSearchParams({ page: String(page.value - 1), size: String(PAGE_SIZE) })
  if (aircraftFilter.value !== ALL_AIRCRAFT) {
    params.set('aircraftId', aircraftFilter.value)
  }
  if (kindFilter.value !== ALL) {
    params.set('kind', kindFilter.value)
  }
  const { data, error } = await useAPI<Page<LogbookEntry>>(`/maintenance/logbook?${params}`, { method: 'GET' })
  errorMessage.value = error.value ? t('maintenance.loadError') : null
  entries.value = data.value?.content ?? []
  total.value = data.value?.totalElements ?? 0
  loaded.value = true
}

watch([aircraftFilter, kindFilter, page], fetchEntries)

const fetchData = async () => {
  const [aircraftResult] = await Promise.all([
    useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' }),
    fetchEntries()
  ])
  if (aircraftResult.error.value) {
    errorMessage.value = t('maintenance.loadError')
  }
  aircraft.value = aircraftResult.data.value ?? []
  // the defect book opens the form for a defect with ?new=1&aircraft=<id>&defect=<id>
  if (queryValue('new') === '1') {
    formDefectId.value = queryValue('defect') ?? null
    openForm(null)
    setQuery({ new: undefined, defect: undefined })
  }
}

// --- detail and form

const openEntryId = computed(() => queryValue('entry') ?? null)
const detailOpen = computed({
  get: () => !!openEntryId.value,
  set: (isOpen: boolean) => {
    if (!isOpen) {
      setQuery({ entry: undefined })
    }
  }
})
const openEntry = (id: string) => setQuery({ entry: id })

const formOpen = ref(false)
const editedEntry = ref<LogbookEntry | null>(null)
const formDefectId = ref<string | null>(null)
// a new entry is written for the aircraft the list is filtered to
const formAircraftId = computed(() => aircraftFilter.value === ALL_AIRCRAFT || aircraftFilter.value === NO_SELECTION ? null : aircraftFilter.value)
const openForm = (entry: LogbookEntry | null) => {
  editedEntry.value = entry
  if (entry) {
    formDefectId.value = null
  }
  formOpen.value = true
}
watch(formOpen, (isOpen) => {
  if (!isOpen) {
    formDefectId.value = null
  }
})
const editEntry = (entry: LogbookEntry) => {
  detailOpen.value = false
  openForm(entry)
}
const onSaved = async (entry: LogbookEntry) => {
  toast.add({ title: t('maintenance.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  await setQuery({ entry: entry.id })
  await fetchEntries()
}

onMounted(fetchData)
</script>
