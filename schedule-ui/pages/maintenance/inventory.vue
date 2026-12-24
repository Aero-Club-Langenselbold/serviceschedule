<template>
  <AppPage
    :title="$t('maintenance.inventory.title')" :description="$t('maintenance.inventory.description')"
    :back="equipmentPage" :back-label="equipmentLabel" :error-message="errorMessage"
  >
    <template v-if="canManageMaintenance" #actions>
      <UButton
        to="/maintenance/stocktaking" color="neutral" variant="outline" icon="i-lucide-clipboard-check" :label="$t('maintenance.stocktaking.title')"
        data-stocktaking-link
      />
      <UButton icon="i-lucide-plus" :label="$t('maintenance.inventory.add')" @click="openForm(null)" />
    </template>

    <UTabs v-model="kind" :items="tabs" :content="false" variant="link" class="mb-4" />

    <div class="mb-4 flex flex-col gap-3 sm:flex-row sm:flex-wrap sm:items-center">
      <UInput v-model="search" icon="i-lucide-search" :placeholder="$t('maintenance.inventory.search')" class="sm:w-64" />
      <USelect v-model="typeFilter" :items="typeFilterItems" :aria-label="$t('maintenance.inventory.fits')" class="sm:w-52" data-fits-filter />
      <USwitch v-model="shortOnly" :label="$t('maintenance.inventory.shortOnly')" class="sm:ml-auto" />
    </div>

    <p v-if="loaded && !visible.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">
      {{ items.some(item => item.kind === kind) ? $t('maintenance.inventory.noMatch') : $t('maintenance.inventory.empty') }}
    </p>
    <ul v-else class="divide-y divide-default overflow-hidden rounded-xl border border-default bg-default">
      <li v-for="item in visible" :key="item.id" :data-item="item.id" class="flex flex-col gap-3 p-4 md:flex-row md:items-center">
        <div class="flex min-w-0 flex-1 items-start gap-3">
          <button
            v-if="item.photoId" type="button" class="shrink-0 rounded focus-visible:outline-2 focus-visible:outline-primary"
            :aria-label="$t('maintenance.inventory.photo.show', { name: item.name })" data-show-inventory-photo @click="photoItem = item"
          >
            <MaintenanceInventoryThumbnail :item-id="item.id" :photo-id="item.photoId" :alt="item.name" size="lg" />
          </button>
          <MaintenanceInventoryThumbnail v-else :item-id="item.id" size="lg" />
          <div class="min-w-0 flex-1 space-y-1">
            <div class="flex flex-wrap items-center gap-2">
              <span class="font-medium text-highlighted">{{ item.name }}</span>
              <UBadge v-if="item.status !== 'OK'" :color="stockColor(item.status)" variant="subtle" size="sm">{{ $t(`maintenance.inventory.status.${item.status}`) }}</UBadge>
            </div>
            <p class="flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted">
              <span v-if="item.stocks.length" class="inline-flex items-center gap-1" data-item-locations>
                <UIcon name="i-lucide-map-pin" class="size-3.5" />{{ locationsLabel(item) }}
              </span>
              <span v-if="item.category" class="inline-flex items-center gap-1" data-item-fits>
                <UIcon :name="categoryIcon(item.category)" class="size-3.5" />{{ appliesToLabel(item) }}
              </span>
              <span v-if="item.compatibleItemIds?.length" class="inline-flex items-center gap-1" data-item-compatible>
                <UIcon name="i-lucide-link" class="size-3.5" />{{ $t('maintenance.inventory.worksWith', { names: compatibleNames(item) }) }}
              </span>
              <span v-if="item.counting === 'COUNT' && item.minQuantity !== null" class="inline-flex items-center gap-1">
                <UIcon name="i-lucide-arrow-down-to-line" class="size-3.5" />{{ $t('maintenance.inventory.minimum', { stock: formatStock({ ...item, quantity: item.minQuantity }) }) }}
              </span>
            </p>
            <p v-if="hasMasterData(item)" class="flex flex-wrap gap-x-3 gap-y-1 text-xs text-muted" data-item-master>
              <span v-if="item.supplier" class="inline-flex items-center gap-1"><UIcon name="i-lucide-store" class="size-3.5" />{{ item.supplier }}</span>
              <ULink v-if="item.supplierPhone" :href="`tel:${item.supplierPhone.replace(/[^0-9+]/g, '')}`" class="inline-flex items-center gap-1" data-item-phone>
                <UIcon name="i-lucide-phone" class="size-3.5" />{{ item.supplierPhone }}
              </ULink>
              <ULink
                v-if="item.supplierWebsite" :href="item.supplierWebsite" target="_blank" rel="noopener noreferrer" class="inline-flex items-center gap-1"
                data-item-website
              >
                <UIcon name="i-lucide-globe" class="size-3.5" />{{ websiteLabel(item.supplierWebsite) }}
              </ULink>
              <span v-if="item.articleNumber" class="inline-flex items-center gap-1">
                <UIcon name="i-lucide-barcode" class="size-3.5" />{{ $t('maintenance.inventory.articleNumberShort', { number: item.articleNumber }) }}
              </span>
              <span v-if="item.price !== null && item.price !== undefined" class="inline-flex items-center gap-1" data-item-price>
                <UIcon name="i-lucide-euro" class="size-3.5" />{{ formatPrice(item) }}
              </span>
            </p>
            <p v-if="item.comment" class="flex items-start gap-1 text-sm text-default">
              <UIcon name="i-lucide-message-square" class="mt-0.5 size-3.5 shrink-0 text-muted" /><span class="whitespace-pre-line">{{ item.comment }}</span>
            </p>
          </div>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-2 md:flex-nowrap md:gap-4">
          <!-- The stock is only shown; everybody raises it by a goods receipt -->
          <div class="flex items-center gap-3">
            <span
              v-if="item.counting === 'COUNT'" class="min-w-20 text-right font-medium tabular-nums text-highlighted"
              :aria-label="$t('maintenance.inventory.countOf', { name: item.name })" data-stock
            >{{ formatStock(item) }}</span>
            <UBadge
              v-else :color="levelColor(item.quantity)" variant="subtle" class="min-w-20 justify-center"
              :aria-label="$t('maintenance.inventory.countOf', { name: item.name })" data-stock
            >{{ levelName(item.quantity) }}</UBadge>
            <UButton
              color="neutral" variant="outline" icon="i-lucide-truck" :label="$t('maintenance.inventory.receipt')" size="sm"
              :disabled="isFull(item)" :title="isFull(item) ? $t('maintenance.inventory.receiptFull') : undefined" data-receipt
              @click="openReceipt(item)"
            />
          </div>

          <div class="ml-auto flex shrink-0 gap-1">
            <UButton color="neutral" variant="ghost" icon="i-lucide-history" :aria-label="$t('maintenance.task.history')" @click="openHistory(item)" />
            <template v-if="canManageMaintenance">
              <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('maintenance.inventory.edit')" @click="openForm(item)" />
              <UButton
                color="neutral" variant="ghost" icon="i-lucide-copy-plus" :aria-label="$t('maintenance.inventory.duplicate')"
                :loading="duplicating === item.id" data-duplicate @click="duplicate(item)"
              />
              <ConfirmationDialog
                variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class=""
                :tooltip="$t('maintenance.inventory.delete')" :modal-title="$t('maintenance.inventory.deleteConfirm')"
                :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')" :on-confirm="() => remove(item)"
              />
            </template>
          </div>
        </div>
      </li>
    </ul>

    <MaintenanceInventoryForm v-model:open="formOpen" :item="edited" :kind="kind" :aircraft-types="aircraftTypes" :items="items" @saved="onSaved" />
    <MaintenanceInventoryHistory v-model:open="historyOpen" :item="historyItem" />
    <UModal :open="!!photoItem" :title="photoItem?.name ?? ''" @update:open="(value: boolean) => { if (!value) photoItem = null }">
      <template #body>
        <MaintenanceInventoryPhoto
          v-if="photoItem?.photoId" :item-id="photoItem.id" :photo-id="photoItem.photoId" :alt="$t('maintenance.inventory.photo.alt', { name: photoItem.name })"
        />
      </template>
    </UModal>
    <MaintenanceInventoryReceipt v-model:open="receiptOpen" :item="receiptItem" @saved="onReceived" />
  </AppPage>
</template>

<script lang="ts" setup>
import type { Aircraft, AircraftTypeOption, InventoryItem, InventoryKind } from '~/types/maintenance'

definePageMeta({
  help: 'maintenance/inventory',
  modules: ['INVENTORY'],
  middleware: ['authenticated']
})

const ALL_TYPES = 'all'

const route = useRoute()
const router = useRouter()
const { t, locale } = useI18n()
const { uses } = useClubsStore()
const { to: equipmentPage, label: equipmentLabel } = useEquipmentPage()
const toast = useToast()
const { canManageMaintenance } = storeToRefs(useUserStore())
const { stockColor, levelName, formatStock, appliesToLabel, categoryLabel } = useMaintenance()

const items = ref<InventoryItem[]>([])
const aircraftTypes = ref<AircraftTypeOption[]>([])
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const search = ref('')
const shortOnly = ref(false)

// The tab lives in the URL, so it survives a reload.
const kind = computed<InventoryKind>({
  get: () => (route.query.kind === 'SPARE_PART' ? 'SPARE_PART' : 'CONSUMABLE'),
  set: (value: InventoryKind) => router.replace({ query: { ...route.query, kind: value === 'SPARE_PART' ? value : undefined } })
})
const tabs = computed(() => (['CONSUMABLE', 'SPARE_PART'] as const).map(value => ({
  label: t(`maintenance.inventory.kindsPlural.${value}`),
  value,
  icon: value === 'CONSUMABLE' ? 'i-lucide-spray-can' : 'i-lucide-cog',
  badge: items.value.filter(item => item.kind === value).length || undefined
})))

/**
 * Filter values: a category ("AIRCRAFT") or a type of a category ("AIRCRAFT|ASK 21"), kept in the URL (?fits=). Links may
 * name an aircraft/equipment instead (?aircraft=<id>, e.g. the winch book), which becomes the type of it once loaded.
 */
const typeFilter = computed({
  get: () => typeof route.query.fits === 'string' && route.query.fits ? route.query.fits : ALL_TYPES,
  set: (value: string) => router.replace({ query: { ...route.query, fits: value === ALL_TYPES ? undefined : value } })
})
const typeFilterItems = computed(() => [
  [{ label: t('maintenance.inventory.allTypes'), value: ALL_TYPES }],
  ...EQUIPMENT_CATEGORIES.map((category) => {
    const types = [...new Set([
      ...aircraftTypes.value.filter(option => option.category === category).map(option => option.type),
      ...items.value.filter(item => item.category === category).flatMap(item => item.aircraftTypes)
    ])].sort((a, b) => a.localeCompare(b))
    return [
      { label: categoryLabel(category), value: category, icon: categoryIcon(category) },
      ...types.map(type => ({ label: type, value: `${category}|${type}`, class: 'ps-7' }))
    ]
  })
])
/** Items usable there: of the category (and type), and consumables without category, which fit everything. */
const fitsFilter = (item: InventoryItem) => {
  if (typeFilter.value === ALL_TYPES) {
    return true
  }
  const [category, type] = typeFilter.value.split('|')
  return (!item.category && item.kind !== 'SPARE_PART')
    || (item.category === category && (!type || !item.aircraftTypes.length || item.aircraftTypes.includes(type)))
}

const visible = computed(() => {
  const query = search.value.trim().toLocaleLowerCase(locale.value)
  return items.value
    .filter(item => item.kind === kind.value)
    .filter(item => !query || item.name.toLocaleLowerCase(locale.value).includes(query)
      || item.stocks.some(stock => stock.location.toLocaleLowerCase(locale.value).includes(query)))
    .filter(fitsFilter)
    .filter(item => !shortOnly.value || item.status !== 'OK')
})

/** The names of the compound material an item works with. */
const compatibleNames = (item: InventoryItem) => item.compatibleItemIds
  .map(id => items.value.find(other => other.id === id)?.name)
  .filter(Boolean)
  .sort((a, b) => a!.localeCompare(b!))
  .join(', ')

/** The storage locations, with their stock for items counted in units ("Regal A: 3 · Keller: 5"). */
const locationsLabel = (item: InventoryItem) => item.counting === 'COUNT'
  ? item.stocks.map(stock => t('maintenance.inventory.stockAtLocation', { location: stock.location, stock: formatStock({ ...item, quantity: stock.quantity }) })).join(' · ')
  : item.stocks.map(stock => stock.location).join(', ')

/** Master data ("Artikelstamm"): supplier, phone, website, article number, price. */
const hasMasterData = (item: InventoryItem) => !!(item.supplier || item.supplierPhone || item.supplierWebsite || item.articleNumber)
  || (item.price !== null && item.price !== undefined)
/** The host and path of a website, without the scheme. */
const websiteLabel = (website: string) => website.replace(/^https?:\/\//i, '').replace(/\/$/, '')
const formatPrice = (item: InventoryItem) => {
  const price = new Intl.NumberFormat(locale.value, { style: 'currency', currency: 'EUR' }).format(item.price!)
  return item.counting === 'COUNT' && item.unit ? t('maintenance.inventory.pricePer', { price, unit: item.unit }) : price
}

const LEVEL_COLORS = { 2: 'success', 1: 'warning', 0: 'error' } as const
const levelColor = (level: number) => LEVEL_COLORS[level as 0 | 1 | 2]

// --- goods receipt: the only change of the stock in the list

const receiptOpen = ref(false)
const receiptItem = ref<InventoryItem | null>(null)
/** A fill level that is already "enough" cannot receive more. */
const isFull = (item: InventoryItem) => item.counting === 'LEVEL' && item.quantity >= INVENTORY_LEVELS[0]

const openReceipt = (item: InventoryItem) => {
  receiptItem.value = item
  receiptOpen.value = true
}

const onReceived = (saved: InventoryItem) => {
  const index = items.value.findIndex(entry => entry.id === saved.id)
  if (index >= 0) {
    items.value[index] = saved
  }
}

// --- administration

const formOpen = ref(false)
const edited = ref<InventoryItem | null>(null)
const historyOpen = ref(false)
const historyItem = ref<InventoryItem | null>(null)

const openForm = (item: InventoryItem | null) => {
  edited.value = item
  formOpen.value = true
}

const openHistory = (item: InventoryItem) => {
  historyItem.value = item
  historyOpen.value = true
}

/** The item whose photo is shown large. */
const photoItem = ref<InventoryItem | null>(null)

const onSaved = async (saved: InventoryItem) => {
  toast.add({ title: t('maintenance.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  if (saved.kind !== kind.value) {
    kind.value = saved.kind
  }
  await fetchData()
}

/** Copies the item (without stock) and opens the copy for editing right away. */
const duplicating = ref<string | null>(null)
const duplicate = async (item: InventoryItem) => {
  duplicating.value = item.id
  const { data, error } = await useAPI<InventoryItem>(`/maintenance/inventory/${item.id}/duplicate`,
    { method: 'POST', body: { name: t('common.copyName', { name: item.name }).slice(0, 255) } })
  duplicating.value = null
  if (error.value || !data.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('maintenance.inventory.duplicated'), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
  openForm(items.value.find(entry => entry.id === data.value!.id) ?? data.value)
}

const remove = async (item: InventoryItem) => {
  const { error } = await useAPI(`/maintenance/inventory/${item.id}`, { method: 'DELETE' })
  toast.add(error.value
    ? { title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' }
    : { title: t('maintenance.deleted'), icon: 'i-lucide-circle-check', color: 'primary' })
  await fetchData()
}

const fetchData = async () => {
  const [itemResult, typeResult] = await Promise.all([
    useAPI<InventoryItem[]>('/maintenance/inventory', { method: 'GET' }),
    uses(...EQUIPMENT_MODULES) ? useAPI<AircraftTypeOption[]>('/maintenance/aircraft/types', { method: 'GET' }) : null
  ])
  errorMessage.value = itemResult.error.value ? t('maintenance.loadError') : null
  items.value = itemResult.data.value ?? []
  aircraftTypes.value = typeResult?.data.value ?? []
  loaded.value = !itemResult.error.value
}

/** ?aircraft=<id> becomes the filter of its category and type. */
const applyAircraftFilter = async () => {
  const aircraftId = route.query.aircraft
  if (typeof aircraftId !== 'string' || !aircraftId || !uses(...EQUIPMENT_MODULES)) {
    return
  }
  const { data } = await useAPI<Aircraft[]>('/maintenance/aircraft', { method: 'GET' })
  const aircraft = data.value?.find(candidate => candidate.id === aircraftId)
  await router.replace({ query: { ...route.query, aircraft: undefined, fits: aircraft ? `${aircraft.category}|${aircraft.type}` : route.query.fits } })
}

onMounted(() => Promise.all([fetchData(), applyAircraftFilter()]))
</script>
