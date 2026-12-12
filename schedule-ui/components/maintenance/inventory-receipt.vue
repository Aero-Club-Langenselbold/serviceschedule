<template>
  <UModal v-model:open="open" :title="item ? $t('maintenance.inventory.receiptOf', { name: item.name }) : $t('maintenance.inventory.receipt')">
    <template #actions>
      <HelpButton topic="maintenance/inventory#receipt" dialog />
    </template>
    <template #body>
      <form v-if="item" id="inventory-receipt" class="space-y-4" @submit.prevent="save">
        <p class="text-sm text-muted" data-stock-now>{{ $t('maintenance.inventory.stockNow', { stock: formatStock(item) }) }}</p>
        <template v-if="item.counting === 'COUNT'">
          <UFormField :label="$t('maintenance.inventory.received')" :help="$t('maintenance.inventory.receivedHint')" required>
            <div class="flex items-center gap-2">
              <UInputNumber
                v-model="received" :min="1" :max="maxReceived" :increment="false" :decrement="false" class="w-40" autofocus
                data-testid="receipt-quantity"
              />
              <span v-if="item.unit" class="text-sm text-muted">{{ item.unit }}</span>
            </div>
          </UFormField>
          <UFormField v-if="item.stocks.length > 1" :label="$t('maintenance.inventory.receiptLocation')" required>
            <USelect v-model="location" :items="locationItems" icon="i-lucide-map-pin" class="w-full sm:w-72" data-testid="receipt-location" />
          </UFormField>
          <p v-else-if="item.stocks.length" class="flex items-center gap-1 text-sm text-muted" data-receipt-location>
            <UIcon name="i-lucide-map-pin" class="size-4" />{{ $t('maintenance.inventory.receiptInto', { location: item.stocks[0]!.location }) }}
          </p>
          <p v-if="received" class="text-sm font-medium text-highlighted" data-stock-after>
            {{ $t('maintenance.inventory.stockAfter', { stock: formatStock({ ...item, quantity: item.quantity + received }) }) }}
          </p>
        </template>
        <UFormField v-else :label="$t('maintenance.inventory.levelAfter')" required>
          <URadioGroup v-model="level" orientation="horizontal" variant="table" :items="levelChoices" data-testid="receipt-level" />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="inventory-receipt" icon="i-lucide-truck" :label="$t('maintenance.inventory.book')" :loading="saving" :disabled="!valid" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { InventoryItem } from '~/types/maintenance'

/**
 * A goods receipt, the only way the inventory list changes the stock: items counted in units take the amount
 * received (added to the stock), fill levels the level after the receipt.
 */
const props = defineProps<{ item: InventoryItem | null }>()
const emit = defineEmits<{ saved: [item: InventoryItem] }>()
const open = defineModel<boolean>('open', { default: false })

const MAX_STOCK = 1_000_000

const { t } = useI18n()
const toast = useToast()
const { formatStock, levelName } = useMaintenance()

// UInputNumber clears to null
const received = ref<number | null>(null)
const level = ref<number>(INVENTORY_LEVELS[0]!)
const saving = ref(false)
// where a receipt of an item with several locations is put (the first one unless chosen)
const location = ref<string>('')
const locationItems = computed(() => (props.item?.stocks ?? []).map(stock => ({
  label: `${stock.location} (${formatStock({ ...props.item!, quantity: stock.quantity })})`, value: stock.location
})))

const maxReceived = computed(() => Math.max(1, MAX_STOCK - (props.item?.quantity ?? 0)))
// only levels above the current one, highest first
const levelChoices = computed(() => INVENTORY_LEVELS
  .filter(value => value > (props.item?.quantity ?? 0))
  .map(value => ({ label: levelName(value), value })))
const valid = computed(() => props.item?.counting === 'LEVEL'
  ? level.value > props.item.quantity
  : !!received.value && received.value >= 1 && received.value <= maxReceived.value)

watch(open, (isOpen) => {
  if (isOpen) {
    received.value = null
    location.value = props.item?.stocks[0]?.location ?? ''
    level.value = levelChoices.value[0]?.value ?? INVENTORY_LEVELS[0]!
  }
}, { immediate: true })

const save = async () => {
  if (!props.item || !valid.value) {
    return
  }
  saving.value = true
  const body = props.item.counting === 'LEVEL'
    ? { quantity: level.value }
    : { quantity: received.value, location: location.value || null }
  const { data, error } = await useAPI<InventoryItem>(`/maintenance/inventory/${props.item.id}/receipt`, { method: 'POST', body })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  toast.add({ title: t('maintenance.inventory.receiptSaved'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('saved', data.value)
}
</script>
