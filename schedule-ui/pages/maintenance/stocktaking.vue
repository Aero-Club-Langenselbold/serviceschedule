<template>
  <AppPage
    :title="$t('maintenance.stocktaking.title')" :description="$t('maintenance.stocktaking.description')"
    back="/maintenance/inventory" :back-label="$t('maintenance.inventory.title')" :error-message="errorMessage"
  >
    <div class="mb-4 space-y-3">
      <div class="flex items-center gap-3">
        <UProgress :model-value="countedCount" :max="Math.max(entries.length, 1)" class="flex-1" />
        <span class="shrink-0 text-sm font-medium tabular-nums text-highlighted" data-progress>
          {{ $t('maintenance.stocktaking.progress', { counted: countedCount, total: entries.length }) }}
        </span>
      </div>
      <div class="flex flex-col gap-3 sm:flex-row sm:items-center">
        <UInput v-model="search" icon="i-lucide-search" :placeholder="$t('maintenance.inventory.search')" class="sm:w-64" data-search />
        <USwitch v-model="openOnly" :label="$t('maintenance.stocktaking.openOnly')" data-open-only />
      </div>
    </div>

    <p v-if="loaded && !items.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted">
      {{ $t('maintenance.inventory.empty') }}
    </p>
    <p v-else-if="loaded && !groups.length" class="rounded-xl border border-dashed border-default bg-default p-6 text-center text-muted" data-all-counted>
      {{ openOnly ? $t('maintenance.stocktaking.allCounted') : $t('maintenance.inventory.noMatch') }}
    </p>

    <!-- by storage location, so the shelves can be walked one after another -->
    <section v-for="group in groups" :key="group.location || '-'" class="mb-6" :data-location="group.location">
      <h2 class="mb-2 flex items-center gap-2 text-sm font-semibold text-muted">
        <UIcon name="i-lucide-map-pin" class="size-4" />{{ group.location || $t('maintenance.stocktaking.noLocation') }}
      </h2>
      <ul class="divide-y divide-default overflow-hidden rounded-xl border border-default bg-default">
        <li
          v-for="entry in group.entries" :key="entry.key" class="flex flex-col gap-3 p-4 sm:flex-row sm:items-center"
          :class="{ 'bg-elevated/50': counts[entry.key] !== undefined }" :data-item="entry.item.id" :data-entry="entry.key"
        >
          <div class="min-w-0 flex-1">
            <p class="font-medium text-highlighted">{{ entry.item.name }}</p>
            <p class="text-sm text-muted">
              {{ $t('maintenance.stocktaking.expected', { stock: formatStock({ ...entry.item, quantity: entry.expected }) }) }}
              <UBadge v-if="differs(entry)" color="warning" variant="subtle" size="sm" class="ml-1" data-difference>
                {{ entry.item.counting === 'COUNT' ? formatChange(entry.item, counts[entry.key]! - entry.expected) : $t('maintenance.stocktaking.changed') }}
              </UBadge>
              <UBadge v-else-if="counts[entry.key] !== undefined" color="success" variant="subtle" size="sm" class="ml-1" data-matches>
                {{ $t('maintenance.stocktaking.matches') }}
              </UBadge>
            </p>
            <!-- the other locations of the item, so its whole stock is in view -->
            <p v-if="entry.others" class="text-xs text-muted" data-other-locations>{{ $t('maintenance.stocktaking.alsoIn', { locations: entry.others }) }}</p>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <template v-if="entry.item.counting === 'COUNT'">
              <UInputNumber
                :model-value="counts[entry.key] ?? null" :min="0" :max="1000000" class="w-36" :placeholder="$t('maintenance.stocktaking.counted')"
                :aria-label="$t('maintenance.stocktaking.countedOf', { name: entryName(entry) })" data-count-input
                @update:model-value="(value: number | null) => setCount(entry, value)"
              />
              <span v-if="entry.item.unit" class="max-w-16 truncate text-sm text-muted">{{ entry.item.unit }}</span>
              <UButton
                icon="i-lucide-check" color="neutral" :variant="counts[entry.key] === entry.expected ? 'solid' : 'outline'"
                :label="$t('maintenance.stocktaking.confirm')" data-confirm-stock @click="setCount(entry, entry.expected)"
              />
            </template>
            <UFieldGroup v-else :aria-label="$t('maintenance.stocktaking.countedOf', { name: entryName(entry) })">
              <UButton
                v-for="level in INVENTORY_LEVELS" :key="level" :label="levelName(level)"
                :color="counts[entry.key] === level ? 'primary' : 'neutral'" :variant="counts[entry.key] === level ? 'solid' : 'outline'"
                :aria-pressed="counts[entry.key] === level" :data-level="level" @click="setCount(entry, level)"
              />
            </UFieldGroup>
            <UButton
              v-if="counts[entry.key] !== undefined" icon="i-lucide-undo-2" color="neutral" variant="ghost"
              :aria-label="$t('maintenance.stocktaking.reset', { name: entryName(entry) })" data-reset-count @click="setCount(entry, null)"
            />
          </div>
        </li>
      </ul>
    </section>

    <!-- what has been counted so far stays on this device until it is saved or discarded -->
    <div v-if="countedCount" class="sticky bottom-0 z-10 -mx-4 mt-4 border-t border-default bg-default/95 px-4 py-3 backdrop-blur sm:mx-0 sm:rounded-xl sm:border" data-summary>
      <div class="flex flex-wrap items-center gap-3">
        <p class="flex-1 text-sm text-default">
          {{ $t('maintenance.stocktaking.summary', { counted: countedCount, differences: differenceCount }) }}
        </p>
        <UButton color="neutral" variant="ghost" icon="i-lucide-trash-2" :label="$t('maintenance.stocktaking.discard')" data-discard @click="discard" />
        <UButton icon="i-lucide-save" :label="$t('maintenance.stocktaking.save')" :loading="saving" data-save-stocktaking @click="confirmOpen = true" />
      </div>
    </div>

    <UModal v-model:open="confirmOpen" :title="$t('maintenance.stocktaking.confirmTitle')">
      <template #body>
        <div class="space-y-4" data-confirm-dialog>
          <p class="text-sm text-default">{{ $t('maintenance.stocktaking.confirmText', { counted: countedCount, differences: differenceCount }) }}</p>
          <ul v-if="differenceCount" class="max-h-72 divide-y divide-default overflow-y-auto rounded-lg border border-default text-sm">
            <li v-for="entry in changedEntries" :key="entry.key" class="flex items-center justify-between gap-3 px-3 py-2">
              <span class="min-w-0 truncate text-highlighted">{{ entryName(entry) }}</span>
              <span class="shrink-0 tabular-nums text-muted">
                {{ formatStock({ ...entry.item, quantity: entry.expected }) }} → {{ formatStock({ ...entry.item, quantity: counts[entry.key]! }) }}
              </span>
            </li>
          </ul>
          <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
            <UButton :label="$t('common.cancel')" color="neutral" variant="outline" @click="confirmOpen = false" />
            <UButton icon="i-lucide-save" :label="$t('maintenance.stocktaking.save')" :loading="saving" data-confirm-save @click="save" />
          </div>
        </div>
      </template>
    </UModal>
  </AppPage>
</template>

<script lang="ts" setup>
import type { InventoryItem } from '~/types/maintenance'

/**
 * Stocktaking of the maintenance administrators: walk the shelves, enter what is really there (or confirm the expected
 * stock with one tap) and save all corrections at once. The counts are kept on the device until then, so a stocktaking
 * can be interrupted.
 */
definePageMeta({
  help: 'maintenance/stocktaking',
  modules: ['INVENTORY'],
  middleware: ['authenticated', 'maintenance-admin']
})

const DRAFT_KEY = 'maintenance.stocktaking'

const { t, locale } = useI18n()
const toast = useToast()
const router = useRouter()
const { formatStock, formatChange, levelName } = useMaintenance()

const items = ref<InventoryItem[]>([])
const counts = reactive<Record<string, number>>({})
const loaded = ref(false)
const errorMessage = ref<string | null>(null)
const search = ref('')
const openOnly = ref(false)
const saving = ref(false)
const confirmOpen = ref(false)

/**
 * One line to count: an item counted in units with locations once per location, every other item once (a fill
 * level under its first location). key: "<itemId>|<location>", the location is empty when counted for the whole item.
 */
type Entry = { key: string, item: InventoryItem, location: string, countedAt: string | null, expected: number, others: string }

const entries = computed<Entry[]>(() => items.value.flatMap((item) => {
  if (item.counting === 'COUNT' && item.stocks.length) {
    return item.stocks.map(stock => ({
      key: `${item.id}|${stock.location}`, item, location: stock.location, countedAt: stock.location, expected: stock.quantity,
      others: item.stocks.filter(other => other !== stock)
        .map(other => t('maintenance.inventory.stockAtLocation', { location: other.location, stock: formatStock({ ...item, quantity: other.quantity }) }))
        .join(' · ')
    }))
  }
  return [{
    key: `${item.id}|`, item, location: item.stocks[0]?.location ?? '', countedAt: null, expected: item.quantity,
    others: item.stocks.slice(1).map(stock => stock.location).join(', ')
  }]
}))

const entryName = (entry: Entry) => entry.countedAt ? `${entry.item.name} (${entry.countedAt})` : entry.item.name
const differs = (entry: Entry) => counts[entry.key] !== undefined && counts[entry.key] !== entry.expected
const countedCount = computed(() => entries.value.filter(entry => counts[entry.key] !== undefined).length)
const changedEntries = computed(() => entries.value.filter(differs))
const differenceCount = computed(() => changedEntries.value.length)

const groups = computed(() => {
  const query = search.value.trim().toLocaleLowerCase(locale.value)
  const visible = entries.value
    .filter(entry => !query || entry.item.name.toLocaleLowerCase(locale.value).includes(query) || entry.location.toLocaleLowerCase(locale.value).includes(query))
    .filter(entry => !openOnly.value || counts[entry.key] === undefined)
  const byLocation = new Map<string, Entry[]>()
  visible.forEach(entry => byLocation.set(entry.location, [...(byLocation.get(entry.location) ?? []), entry]))
  // items without location last
  return [...byLocation.entries()]
    .sort(([a], [b]) => (a ? 0 : 1) - (b ? 0 : 1) || a.localeCompare(b, locale.value))
    .map(([location, list]) => ({ location, entries: list.sort((a, b) => a.item.name.localeCompare(b.item.name, locale.value)) }))
})

const storeDraft = () => {
  try {
    if (Object.keys(counts).length) {
      localStorage.setItem(DRAFT_KEY, JSON.stringify(counts))
    } else {
      localStorage.removeItem(DRAFT_KEY)
    }
  } catch {
    // private mode or blocked storage: the counts are just not kept
  }
}

const setCount = (entry: Entry, value: number | null) => {
  if (value === null || value === undefined) {
    delete counts[entry.key]
  } else {
    counts[entry.key] = value
  }
  storeDraft()
}

const discard = () => {
  Object.keys(counts).forEach(key => delete counts[key])
  storeDraft()
}

const save = async () => {
  saving.value = true
  const { data, error } = await useAPI<{ counted: number, corrected: number }>('/maintenance/inventory/stocktaking', {
    method: 'POST',
    body: {
      counts: entries.value.filter(entry => counts[entry.key] !== undefined)
        .map(entry => ({ itemId: entry.item.id, location: entry.countedAt, quantity: counts[entry.key] }))
    }
  })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  confirmOpen.value = false
  discard()
  toast.add({ title: t('maintenance.stocktaking.saved', { counted: data.value.counted, corrected: data.value.corrected }), icon: 'i-lucide-circle-check', color: 'primary' })
  await router.push('/maintenance/inventory')
}

onMounted(async () => {
  const { data, error } = await useAPI<InventoryItem[]>('/maintenance/inventory', { method: 'GET' })
  errorMessage.value = error.value ? t('maintenance.loadError') : null
  items.value = data.value ?? []
  loaded.value = !error.value
  // counts of an interrupted stocktaking, as long as their items and locations still exist
  try {
    const draft = JSON.parse(localStorage.getItem(DRAFT_KEY) ?? '{}') as Record<string, number>
    Object.entries(draft).filter(([key, value]) => typeof value === 'number' && entries.value.some(entry => entry.key === key))
      .forEach(([key, value]) => { counts[key] = value })
  } catch {
    // no usable draft
  }
})
</script>
