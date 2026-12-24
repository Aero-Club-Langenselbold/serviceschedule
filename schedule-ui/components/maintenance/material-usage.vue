<template>
  <section class="space-y-3" data-material-usage>
    <h3 class="text-sm font-semibold text-highlighted">{{ $t('maintenance.material.title') }}</h3>
    <p v-if="!materials.length" class="text-sm text-muted">{{ $t('maintenance.material.none') }}</p>
    <ul v-else class="divide-y divide-default rounded-lg border border-default">
      <li v-for="line in materials" :key="line.id" class="flex flex-wrap items-center gap-x-3 gap-y-2 px-3 py-2" data-material>
        <span class="min-w-0 flex-1">
          <span class="block truncate font-medium text-highlighted">{{ line.name }}</span>
          <span class="block text-xs text-muted">
            {{ line.usedBy?.name ?? $t('common.unknownUser') }} · {{ formatWhen(line.usedAt) }}
            <template v-if="!line.counting"> · {{ $t('maintenance.material.itemDeleted') }}</template>
            <template v-else-if="line.counting === 'LEVEL'"> · {{ $t('maintenance.material.levelOnly') }}</template>
          </span>
        </span>
        <span v-if="line.editable && line.counting === 'COUNT' && line.quantity !== null" class="flex items-center gap-2">
          <UInputNumber
            v-model="drafts[line.id]" :min="1" :max="1000000" size="sm" class="w-32"
            :aria-label="$t('maintenance.material.quantityOf', { name: line.name })" data-material-quantity
          />
          <span v-if="line.unit" class="text-sm text-muted">{{ line.unit }}</span>
          <UButton
            v-if="drafts[line.id] !== line.quantity" icon="i-lucide-check" size="sm" :loading="busy" :disabled="!drafts[line.id]"
            :aria-label="$t('maintenance.material.saveQuantity', { name: line.name })" data-save-material
            @click="send(`/materials/${line.id}`, 'PUT', { quantity: drafts[line.id] })"
          />
        </span>
        <span v-else-if="line.quantity !== null" class="text-sm font-medium text-highlighted">{{ line.quantity }} {{ line.unit ?? '' }}</span>
        <UButton
          v-if="line.editable" icon="i-lucide-x" color="neutral" variant="ghost" size="sm" :disabled="busy"
          :aria-label="$t('maintenance.material.remove', { name: line.name })" data-remove-material
          @click="send(`/materials/${line.id}`, 'DELETE')"
        />
      </li>
    </ul>

    <form v-if="!locked" class="space-y-1" data-add-material-form @submit.prevent="add">
      <div class="flex flex-wrap items-center gap-2">
        <USelectMenu
          v-model="itemId" :items="choices" value-key="value" class="min-w-0 flex-1 basis-56" :placeholder="$t('maintenance.material.itemPlaceholder')"
          :search-input="{ placeholder: $t('maintenance.inventory.search') }" icon="i-lucide-package" :aria-label="$t('maintenance.material.item')" data-add-material
        >
          <template #item-leading="{ item }">
            <MaintenanceInventoryThumbnail :item-id="item.value" :photo-id="item.photoId" />
          </template>
        </USelectMenu>
        <span v-if="chosen?.counting === 'COUNT'" class="flex items-center gap-2">
          <UInputNumber v-model="quantity" :min="1" :max="1000000" class="w-32" :aria-label="$t('maintenance.material.quantity')" data-add-material-quantity />
          <span v-if="chosen.unit" class="text-sm text-muted">{{ chosen.unit }}</span>
        </span>
        <UButton type="submit" color="neutral" variant="outline" icon="i-lucide-package-plus" :label="$t('maintenance.material.add')" :loading="busy" :disabled="!canAdd" data-add-material-submit />
      </div>
      <p class="text-xs text-muted">
        <template v-if="chosen?.counting === 'COUNT'">{{ $t('maintenance.material.stock', { quantity: `${chosen.quantity}${chosen.unit ? ` ${chosen.unit}` : ''}` }) }} · </template>
        {{ $t('maintenance.material.hint') }}
      </p>
    </form>
  </section>
</template>

<script lang="ts" setup>
import type { EquipmentCategory, InventoryItem, MaterialUsage } from '~/types/maintenance'

/**
 * Material of the inventory used for a task or a defect. The parent sends the changes (paths relative to the task or
 * defect, e.g. `/materials`) and shows the answer; the server books the stock and decides who may change a line.
 */
const props = defineProps<{
  materials: MaterialUsage[]
  aircraftType: string
  aircraftCategory: EquipmentCategory
  locked: boolean
  busy: boolean
  send: (path: string, method: 'POST' | 'PUT' | 'DELETE', body?: object) => Promise<boolean>
}>()

const { formatWhen } = useMaintenance()

const items = ref<InventoryItem[]>([])
const itemId = ref<string | undefined>(undefined)
const quantity = ref<number | null>(1)
const drafts = ref<Record<string, number | null>>({})

/** Items of the inventory that fit the aircraft (spare parts: its category and types, no types = all of the category). */
const choices = computed(() => items.value
  .filter(item => itemFits(item, { category: props.aircraftCategory, type: props.aircraftType }))
  .map(item => ({ label: item.name, value: item.id, photoId: item.photoId ?? null })))
const chosen = computed(() => items.value.find(item => item.id === itemId.value))
const canAdd = computed(() => !!chosen.value && !props.busy && (chosen.value.counting !== 'COUNT' || (quantity.value ?? 0) >= 1))

const loadItems = async () => {
  const { data } = await useAPI<InventoryItem[]>('/maintenance/inventory', { method: 'GET' })
  items.value = data.value ?? []
}

// every change of the material moves the stock, so the shown stock is loaded again
watch(() => props.materials, (materials) => {
  drafts.value = Object.fromEntries(materials.map(line => [line.id, line.quantity]))
  if (!props.locked) {
    loadItems()
  }
}, { immediate: true })

watch(itemId, () => {
  quantity.value = 1
})

const send = (path: string, method: 'POST' | 'PUT' | 'DELETE', body?: object) => props.send(path, method, body)

const add = async () => {
  if (!chosen.value || !canAdd.value) {
    return
  }
  const counted = chosen.value.counting === 'COUNT'
  if (await send('/materials', 'POST', { itemId: chosen.value.id, quantity: counted ? quantity.value : null })) {
    itemId.value = undefined
  }
}
</script>
