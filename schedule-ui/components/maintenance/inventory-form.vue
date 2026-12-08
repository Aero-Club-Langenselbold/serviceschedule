<template>
  <UModal v-model:open="open" :title="item ? $t('maintenance.inventory.edit') : $t('maintenance.inventory.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #body>
      <form id="inventory-form" class="space-y-5" @submit.prevent="save">
        <UFormField :label="$t('maintenance.inventory.name')" required>
          <UInput v-model="form.name" :placeholder="$t('maintenance.inventory.namePlaceholder')" maxlength="255" class="w-full" autofocus />
        </UFormField>
        <UFormField :label="$t('maintenance.inventory.kind')">
          <URadioGroup v-model="form.kind" orientation="horizontal" variant="table" :items="kindItems" />
        </UFormField>
        <div class="grid gap-4 sm:grid-cols-2">
          <UFormField :label="$t('maintenance.inventory.location')">
            <UInput v-model="location" :placeholder="$t('maintenance.inventory.locationPlaceholder')" maxlength="255" class="w-full" />
          </UFormField>
        </div>
        <div class="grid gap-4 sm:grid-cols-2">
          <UFormField :label="$t('maintenance.inventory.fitsCategory')" :required="form.kind === 'SPARE_PART'">
            <USelect v-model="categoryChoice" :items="categoryChoices" class="w-full" data-testid="inventory-category" />
          </UFormField>
          <UFormField
            v-if="form.category" :label="$t('maintenance.inventory.fits')"
            :hint="form.aircraftTypes.length ? undefined : $t('maintenance.templates.allTypes')"
          >
            <USelectMenu
              v-model="form.aircraftTypes" :items="typeItems" multiple create-item class="w-full" :placeholder="$t('maintenance.templates.allTypes')"
              data-testid="inventory-types" @create="addType"
            />
          </UFormField>
        </div>
        <p class="-mt-3 text-xs text-muted">{{ form.category ? $t('maintenance.inventory.fitsHint') : $t('maintenance.inventory.allEquipmentHint') }}</p>
        <UFormField :label="$t('maintenance.inventory.compatible')" :help="$t('maintenance.inventory.compatibleHint')">
          <USelectMenu
            v-model="form.compatibleItemIds" :items="compatibleChoices" value-key="value" multiple class="w-full"
            :placeholder="$t('maintenance.inventory.compatibleNone')" :search-input="{ placeholder: $t('maintenance.inventory.search') }"
            icon="i-lucide-link" data-testid="inventory-compatible"
          />
        </UFormField>
        <UFormField :label="$t('maintenance.inventory.counting')">
          <URadioGroup v-model="counting" orientation="horizontal" variant="table" :items="countingItems" />
        </UFormField>
        <div v-if="form.counting === 'COUNT'" class="grid gap-4 sm:grid-cols-3">
          <UFormField :label="$t('maintenance.inventory.quantity')">
            <UInputNumber v-model="form.quantity" :min="0" :max="1000000" class="w-full" />
          </UFormField>
          <UFormField :label="$t('maintenance.inventory.unit')">
            <UInput v-model="unit" :placeholder="$t('maintenance.inventory.unitPlaceholder')" maxlength="30" class="w-full" />
          </UFormField>
          <UFormField :label="$t('maintenance.inventory.minQuantity')" :help="$t('maintenance.inventory.minQuantityHint')">
            <UInputNumber v-model="minQuantity" :min="0" :max="1000000" class="w-full" />
          </UFormField>
        </div>
        <UFormField v-else :label="$t('maintenance.inventory.quantity')">
          <URadioGroup v-model="form.quantity" orientation="horizontal" variant="table" :items="levelItems" />
        </UFormField>
        <UFormField :label="$t('maintenance.inventory.comment')" :help="$t('maintenance.inventory.commentHint')">
          <UTextarea v-model="comment" :rows="2" autoresize maxlength="5000" class="w-full" />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="inventory-form" :label="$t('common.save')" :loading="saving" :disabled="!form.name.trim()" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { AircraftTypeOption, EquipmentCategory, InventoryCounting, InventoryItem, InventoryItemInput, InventoryKind } from '~/types/maintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

/** items: the whole inventory, to choose the compound material the item works with. */
const props = defineProps<{ item?: InventoryItem | null, aircraftTypes: AircraftTypeOption[], kind?: InventoryKind, items?: InventoryItem[] }>()
const emit = defineEmits<{ saved: [item: InventoryItem] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { levelName, categoryItems } = useMaintenance()

const empty = (): InventoryItemInput => ({
  name: '', kind: props.kind ?? 'CONSUMABLE', location: null, counting: 'COUNT', quantity: 0,
  minQuantity: null, unit: null, comment: null, category: null, aircraftTypes: [], compatibleItemIds: []
})
const form = ref<InventoryItemInput>(empty())
const location = ref('')
const unit = ref('')
const comment = ref('')
// UInputNumber clears to null; null means "no minimum"
const minQuantity = ref<number | null>(null)
const createdTypes = ref<string[]>([])
const saving = ref(false)

const kindItems = computed(() => (['CONSUMABLE', 'SPARE_PART'] as const).map(value => ({ label: t(`maintenance.inventory.kinds.${value}`), value })))
const countingItems = computed(() => (['COUNT', 'LEVEL'] as const).map(value => ({ label: t(`maintenance.inventory.countings.${value}`), value })))
const levelItems = computed(() => INVENTORY_LEVELS.map(value => ({ label: levelName(value), value })))
// A spare part needs a category, a consumable may have one (none = fits everything); types are kept only within the category.
const categoryChoices = computed(() => form.value.kind === 'SPARE_PART'
  ? categoryItems.value
  : [{ label: t('maintenance.inventory.allEquipment'), value: NO_SELECTION, icon: 'i-lucide-boxes' }, ...categoryItems.value])
const categoryChoice = computed({
  get: () => form.value.category ?? NO_SELECTION,
  set: (value: EquipmentCategory | typeof NO_SELECTION) => {
    const chosen = value === NO_SELECTION ? null : value
    if (chosen !== form.value.category) {
      form.value.category = chosen
      form.value.aircraftTypes = []
      createdTypes.value = []
    }
  }
})
// a spare part cannot go without category: switching the kind starts it with aircraft
watch(() => form.value.kind, (kind) => {
  if (kind === 'SPARE_PART' && !form.value.category) {
    categoryChoice.value = 'AIRCRAFT'
  }
})
// every other item; a link counts for both items, so the list shows links set in the other item too
const compatibleChoices = computed(() => (props.items ?? [])
  .filter(other => other.id !== props.item?.id)
  .map(other => ({ label: other.name, value: other.id, description: t(`maintenance.inventory.kinds.${other.kind}`) })))
const typeItems = computed(() => [...new Set([
  ...props.aircraftTypes.filter(option => option.category === form.value.category).map(option => option.type),
  ...createdTypes.value, ...form.value.aircraftTypes
])].sort((a, b) => a.localeCompare(b)))

// Switching the counting starts with a sensible stock: "enough" for a level, nothing for a count.
const counting = computed({
  get: () => form.value.counting,
  set: (value: InventoryCounting) => {
    if (value !== form.value.counting) {
      form.value.counting = value
      form.value.quantity = value === 'LEVEL' ? 2 : 0
    }
  }
})

watch(open, (isOpen) => {
  if (isOpen) {
    form.value = props.item
      ? { ...props.item, aircraftTypes: [...props.item.aircraftTypes], compatibleItemIds: [...(props.item.compatibleItemIds ?? [])] }
      : empty()
    if (form.value.kind === 'SPARE_PART' && !form.value.category) {
      form.value.category = 'AIRCRAFT'
    }
    location.value = props.item?.location ?? ''
    unit.value = props.item?.unit ?? ''
    comment.value = props.item?.comment ?? ''
    minQuantity.value = props.item?.minQuantity ?? null
    createdTypes.value = []
  }
}, { immediate: true })

const addType = (type: string) => {
  const trimmed = type.trim()
  if (trimmed && !form.value.aircraftTypes.includes(trimmed)) {
    createdTypes.value.push(trimmed)
    form.value.aircraftTypes.push(trimmed)
  }
}

const save = async () => {
  if (!form.value.name.trim()) {
    return
  }
  saving.value = true
  const count = form.value.counting === 'COUNT'
  const body = {
    ...form.value,
    quantity: form.value.quantity ?? 0,
    location: location.value.trim() || null,
    unit: count ? unit.value.trim() || null : null,
    minQuantity: count ? minQuantity.value : null,
    comment: comment.value.trim() || null,
    category: form.value.category,
    aircraftTypes: form.value.category ? form.value.aircraftTypes : []
  }
  const { data, error } = props.item
    ? await useAPI<InventoryItem>(`/maintenance/inventory/${props.item.id}`, { method: 'PUT', body })
    : await useAPI<InventoryItem>('/maintenance/inventory', { method: 'POST', body })
  saving.value = false

  if (error.value) {
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('saved', data.value as InventoryItem)
}
</script>
