<template>
  <UModal v-model:open="open" :title="item ? $t('maintenance.inventory.historyOf', { name: item.name }) : $t('maintenance.task.history')">
    <template #actions>
      <HelpButton topic="maintenance/inventory#history" dialog />
    </template>
    <template #body>
      <p v-if="loading" class="text-sm text-muted">{{ $t('maintenance.inventory.loadingHistory') }}</p>
      <p v-else-if="!entries.length" class="text-sm text-muted">{{ $t('maintenance.inventory.noHistory') }}</p>
      <ol v-else class="space-y-3">
        <li v-for="entry in entries" :key="entry.id" class="flex gap-3 text-sm">
          <UIcon :name="icons[entry.action]" class="mt-0.5 size-4 shrink-0 text-muted" />
          <div class="min-w-0">
            <p class="text-default">
              <span class="font-medium text-highlighted">{{ $t(`maintenance.inventory.actions.${entry.action}`) }}</span>
              <template v-if="item && amount(entry)"> · <span class="tabular-nums" data-history-amount>{{ amount(entry) }}</span></template>
            </p>
            <p class="text-xs text-muted">{{ entry.actor?.name ?? $t('maintenance.task.unknownUser') }} · {{ formatWhen(entry.createdAt) }}</p>
          </div>
        </li>
      </ol>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { InventoryHistoryAction, InventoryHistoryEntry, InventoryItem } from '~/types/maintenance'

const props = defineProps<{ item: InventoryItem | null }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const { formatStock, formatChange, formatWhen } = useMaintenance()

const entries = ref<InventoryHistoryEntry[]>([])
const loading = ref(false)
const icons: Record<InventoryHistoryAction, string> = {
  CREATED: 'i-lucide-plus', UPDATED: 'i-lucide-pencil', COUNTED: 'i-lucide-hash', STOCKTAKEN: 'i-lucide-clipboard-check', RECEIVED: 'i-lucide-truck',
  LOGBOOK_CONSUMED: 'i-lucide-package-minus', TASK_CONSUMED: 'i-lucide-package-minus', DEFECT_CONSUMED: 'i-lucide-package-minus', WINCH_CONSUMED: 'i-lucide-package-minus',
  LOGBOOK_RETURNED: 'i-lucide-package-plus', TASK_RETURNED: 'i-lucide-package-plus', DEFECT_RETURNED: 'i-lucide-package-plus', WINCH_RETURNED: 'i-lucide-package-plus'
}
const BOOKED: InventoryHistoryAction[] = ['LOGBOOK_CONSUMED', 'TASK_CONSUMED', 'DEFECT_CONSUMED', 'WINCH_CONSUMED',
  'LOGBOOK_RETURNED', 'TASK_RETURNED', 'DEFECT_RETURNED', 'WINCH_RETURNED']

/**
 * Material taken out or booked back shows only how much ("−3 Dosen"), not what is left; counts show the stock found
 * and the difference, creating and editing the stock.
 */
const amount = (entry: InventoryHistoryEntry) => {
  const item = props.item
  if (!item) {
    return ''
  }
  if (BOOKED.includes(entry.action)) {
    return entry.change === null ? '' : formatChange(item, entry.change)
  }
  if (entry.quantity === null) {
    return ''
  }
  const stock = formatStock({ ...item, quantity: entry.quantity })
  if ((entry.action === 'COUNTED' || entry.action === 'STOCKTAKEN' || entry.action === 'RECEIVED') && entry.change !== null && item.counting === 'COUNT') {
    return t('maintenance.inventory.countedChange', { stock, change: entry.change > 0 ? `+${entry.change}` : entry.change < 0 ? `−${-entry.change}` : '±0' })
  }
  return stock
}

watch(open, async (isOpen) => {
  if (!isOpen || !props.item) {
    return
  }
  loading.value = true
  entries.value = []
  const { data } = await useAPI<InventoryHistoryEntry[]>(`/maintenance/inventory/${props.item.id}/history`, { method: 'GET' })
  entries.value = data.value ?? []
  loading.value = false
}, { immediate: true })
</script>
