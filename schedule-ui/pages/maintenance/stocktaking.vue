<template>
  <AppPage
    :title="$t('maintenance.stocktaking.title')" :description="$t('maintenance.stocktaking.description')"
    back="/maintenance/inventory" :back-label="$t('maintenance.inventory.title')" :error-message="errorMessage"
  >
    <div class="mb-4 space-y-3">
      <div class="flex items-center gap-3">
        <UProgress :model-value="countedCount" :max="Math.max(items.length, 1)" class="flex-1" />
        <span class="shrink-0 text-sm font-medium tabular-nums text-highlighted" data-progress>
          {{ $t('maintenance.stocktaking.progress', { counted: countedCount, total: items.length }) }}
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
    <section v-for="group in groups" :key="group.location" class="mb-6" :data-location="group.location">
      <h2 class="mb-2 flex items-center gap-2 text-sm font-semibold text-muted">
        <UIcon name="i-lucide-map-pin" class="size-4" />{{ group.location || $t('maintenance.stocktaking.noLocation') }}
      </h2>
      <ul class="divide-y divide-default overflow-hidden rounded-xl border border-default bg-default">
        <li
          v-for="item in group.items" :key="item.id" class="flex flex-col gap-3 p-4 sm:flex-row sm:items-center"
          :class="{ 'bg-elevated/50': counts[item.id] !== undefined }" :data-item="item.id"
        >
          <div class="min-w-0 flex-1">
            <p class="font-medium text-highlighted">{{ item.name }}</p>
            <p class="text-sm text-muted">
              {{ $t('maintenance.stocktaking.expected', { stock: formatStock(item) }) }}
              <UBadge v-if="differs(item)" color="warning" variant="subtle" size="sm" class="ml-1" data-difference>
                {{ item.counting === 'COUNT' ? formatChange(item, counts[item.id]! - item.quantity) : $t('maintenance.stocktaking.changed') }}
              </UBadge>
              <UBadge v-else-if="counts[item.id] !== undefined" color="success" variant="subtle" size="sm" class="ml-1" data-matches>
                {{ $t('maintenance.stocktaking.matches') }}
              </UBadge>
            </p>
          </div>

          <div class="flex flex-wrap items-center gap-2">
            <template v-if="item.counting === 'COUNT'">
              <UInputNumber
                :model-value="counts[item.id] ?? null" :min="0" :max="1000000" class="w-36" :placeholder="$t('maintenance.stocktaking.counted')"
                :aria-label="$t('maintenance.stocktaking.countedOf', { name: item.name })" data-count-input
                @update:model-value="(value: number | null) => setCount(item, value)"
              />
              <span v-if="item.unit" class="max-w-16 truncate text-sm text-muted">{{ item.unit }}</span>
              <UButton
                icon="i-lucide-check" color="neutral" :variant="counts[item.id] === item.quantity ? 'solid' : 'outline'"
                :label="$t('maintenance.stocktaking.confirm')" data-confirm-stock @click="setCount(item, item.quantity)"
              />
            </template>
            <UFieldGroup v-else :aria-label="$t('maintenance.stocktaking.countedOf', { name: item.name })">
              <UButton
                v-for="level in INVENTORY_LEVELS" :key="level" :label="levelName(level)"
                :color="counts[item.id] === level ? 'primary' : 'neutral'" :variant="counts[item.id] === level ? 'solid' : 'outline'"
                :aria-pressed="counts[item.id] === level" :data-level="level" @click="setCount(item, level)"
              />
            </UFieldGroup>
            <UButton
              v-if="counts[item.id] !== undefined" icon="i-lucide-undo-2" color="neutral" variant="ghost"
              :aria-label="$t('maintenance.stocktaking.reset', { name: item.name })" data-reset-count @click="setCount(item, null)"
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
            <li v-for="item in changedItems" :key="item.id" class="flex items-center justify-between gap-3 px-3 py-2">
              <span class="min-w-0 truncate text-highlighted">{{ item.name }}</span>
              <span class="shrink-0 tabular-nums text-muted">{{ formatStock(item) }} → {{ formatStock({ ...item, quantity: counts[item.id]! }) }}</span>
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

const differs = (item: InventoryItem) => counts[item.id] !== undefined && counts[item.id] !== item.quantity
const countedCount = computed(() => items.value.filter(item => counts[item.id] !== undefined).length)
const changedItems = computed(() => items.value.filter(differs))
const differenceCount = computed(() => changedItems.value.length)

const groups = computed(() => {
  const query = search.value.trim().toLocaleLowerCase(locale.value)
  const visible = items.value
    .filter(item => !query || item.name.toLocaleLowerCase(locale.value).includes(query) || item.location?.toLocaleLowerCase(locale.value).includes(query))
    .filter(item => !openOnly.value || counts[item.id] === undefined)
  const byLocation = new Map<string, InventoryItem[]>()
  visible.forEach(item => byLocation.set(item.location ?? '', [...(byLocation.get(item.location ?? '') ?? []), item]))
  // items without location last
  return [...byLocation.entries()]
    .sort(([a], [b]) => (a ? 0 : 1) - (b ? 0 : 1) || a.localeCompare(b, locale.value))
    .map(([location, list]) => ({ location, items: list.sort((a, b) => a.name.localeCompare(b.name, locale.value)) }))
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

const setCount = (item: InventoryItem, value: number | null) => {
  if (value === null || value === undefined) {
    delete counts[item.id]
  } else {
    counts[item.id] = value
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
    body: { counts: items.value.filter(item => counts[item.id] !== undefined).map(item => ({ itemId: item.id, quantity: counts[item.id] })) }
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
  // counts of an interrupted stocktaking, as long as their items still exist
  try {
    const draft = JSON.parse(localStorage.getItem(DRAFT_KEY) ?? '{}') as Record<string, number>
    Object.entries(draft).filter(([id, value]) => typeof value === 'number' && items.value.some(item => item.id === id))
      .forEach(([id, value]) => { counts[id] = value })
  } catch {
    // no usable draft
  }
})
</script>
