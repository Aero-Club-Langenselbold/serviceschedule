<template>
  <UModal v-model:open="open" :title="item ? $t('maintenance.inventory.edit') : $t('maintenance.inventory.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="maintenance/inventory#item" dialog />
    </template>
    <template #body>
      <form id="inventory-form" class="space-y-5" @submit.prevent="save">
        <UFormField :label="$t('maintenance.inventory.name')" required>
          <UInput v-model="form.name" :placeholder="$t('maintenance.inventory.namePlaceholder')" maxlength="255" class="w-full" autofocus />
        </UFormField>
        <UFormField :label="$t('maintenance.inventory.kind')">
          <URadioGroup v-model="form.kind" orientation="horizontal" variant="table" :items="kindItems" />
        </UFormField>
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
          >
            <template #item-leading="{ item }">
              <MaintenanceInventoryThumbnail :item-id="item.value" :photo-id="item.photoId" />
            </template>
          </USelectMenu>
        </UFormField>
        <UFormField :label="$t('maintenance.inventory.counting')">
          <URadioGroup v-model="counting" orientation="horizontal" variant="table" :items="countingItems" />
        </UFormField>
        <div v-if="form.counting === 'COUNT'" class="grid gap-4 sm:grid-cols-2">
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

        <!-- storage locations: items counted in units keep a stock in each, which add up to the whole stock -->
        <UFormField
          :label="form.counting === 'COUNT' ? $t('maintenance.inventory.locationsAndStock') : $t('maintenance.inventory.locations')"
          :help="form.counting === 'COUNT' ? $t('maintenance.inventory.locationsHint') : $t('maintenance.inventory.locationsLevelHint')"
          :error="locationError" data-testid="inventory-stocks"
        >
          <div class="space-y-2">
            <div v-for="(stock, index) in stocks" :key="stock.key" class="flex items-center gap-2" data-stock-row>
              <UInput
                v-model="stock.location" icon="i-lucide-map-pin" maxlength="255" class="min-w-0 flex-1"
                :placeholder="$t('maintenance.inventory.locationPlaceholder')" :aria-label="$t('maintenance.inventory.location')" data-stock-location
              />
              <template v-if="form.counting === 'COUNT'">
                <UInputNumber
                  v-model="stock.quantity" :min="0" :max="1000000" :increment="false" :decrement="false" class="w-28"
                  :aria-label="$t('maintenance.inventory.stockAt', { location: stock.location || $t('maintenance.inventory.location') })" data-stock-quantity
                />
                <span v-if="unit.trim()" class="hidden w-12 truncate text-sm text-muted sm:inline">{{ unit.trim() }}</span>
              </template>
              <UButton
                color="neutral" variant="ghost" icon="i-lucide-x" :aria-label="$t('maintenance.inventory.removeLocation')" data-remove-location
                @click="removeLocation(index)"
              />
            </div>
            <!-- without locations the stock is kept for the item as a whole -->
            <UInputNumber
              v-if="form.counting === 'COUNT' && !stocks.length" v-model="form.quantity" :min="0" :max="1000000" :increment="false" :decrement="false"
              class="w-40" :aria-label="$t('maintenance.inventory.quantity')" data-testid="inventory-quantity"
            />
            <div class="flex flex-wrap items-center justify-between gap-2">
              <UButton
                color="neutral" variant="outline" size="sm" icon="i-lucide-plus" :label="$t('maintenance.inventory.addLocation')" data-add-location
                @click="addLocation"
              />
              <span v-if="form.counting === 'COUNT' && stocks.length" class="text-sm font-medium text-highlighted" data-stock-total>
                {{ $t('maintenance.inventory.totalStock', { stock: formatStock({ counting: 'COUNT', quantity: stockTotal, unit: unit.trim() || null }) }) }}
              </span>
            </div>
          </div>
        </UFormField>
        <fieldset class="space-y-4 rounded-lg border border-default p-4" data-testid="inventory-master-data">
          <legend class="px-1 text-sm font-medium text-highlighted">{{ $t('maintenance.inventory.masterData') }}</legend>
          <div class="grid gap-4 sm:grid-cols-2">
            <UFormField :label="$t('maintenance.inventory.supplier')" class="sm:col-span-2">
              <UInput v-model="master.supplier" icon="i-lucide-store" maxlength="255" class="w-full" data-testid="inventory-supplier" />
            </UFormField>
            <UFormField :label="$t('maintenance.inventory.supplierPhone')" :error="phoneError">
              <UInput v-model="master.supplierPhone" type="tel" icon="i-lucide-phone" maxlength="50" class="w-full" data-testid="inventory-phone" />
            </UFormField>
            <UFormField :label="$t('maintenance.inventory.supplierWebsite')" :error="websiteError">
              <UInput
                v-model="master.supplierWebsite" type="text" inputmode="url" autocomplete="url" icon="i-lucide-globe" maxlength="480" class="w-full"
                :placeholder="$t('maintenance.inventory.supplierWebsitePlaceholder')" data-testid="inventory-website"
              />
            </UFormField>
            <UFormField :label="$t('maintenance.inventory.articleNumber')">
              <UInput v-model="master.articleNumber" icon="i-lucide-barcode" maxlength="100" class="w-full" data-testid="inventory-article-number" />
            </UFormField>
            <UFormField :label="$t('maintenance.inventory.price')" :help="$t('maintenance.inventory.priceHint')">
              <UInputNumber
                v-model="master.price" :min="0" :max="99999999.99" :step="0.01" :increment="false" :decrement="false"
                :format-options="{ style: 'currency', currency: 'EUR' }" class="w-full" data-testid="inventory-price"
              />
            </UFormField>
          </div>
        </fieldset>
        <UFormField :label="$t('maintenance.inventory.comment')" :help="$t('maintenance.inventory.commentHint')">
          <UTextarea v-model="comment" :rows="2" autoresize maxlength="5000" class="w-full" />
        </UFormField>
        <!-- the photo is stored with the button "Speichern", also for a new item -->
        <fieldset class="space-y-2" data-testid="inventory-photo">
          <legend class="text-sm font-medium text-highlighted">{{ $t('maintenance.inventory.photo.title') }}</legend>
          <p class="text-xs text-muted">{{ $t('maintenance.inventory.photo.hint') }}</p>
          <MaintenanceInventoryPhoto
            v-if="photoFile || shownPhotoId" :item-id="item?.id" :photo-id="shownPhotoId" :file="photoFile"
            :alt="$t('maintenance.inventory.photo.alt', { name: form.name })" class="max-w-sm"
          />
          <div class="flex flex-wrap items-center gap-2">
            <PhotoPicker
              :multiple="false" :label="photoFile || shownPhotoId ? $t('maintenance.inventory.photo.replace') : $t('maintenance.inventory.photo.choose')"
              data-choose-inventory-photo @files="choosePhoto"
            />
            <UButton
              v-if="photoFile || shownPhotoId" color="error" variant="ghost" size="sm" icon="i-lucide-trash-2" :label="$t('maintenance.inventory.photo.remove')"
              data-remove-inventory-photo @click="dropPhoto"
            />
          </div>
        </fieldset>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="inventory-form" :label="$t('common.save')" :loading="saving" :disabled="!form.name.trim() || !!phoneError || !!websiteError || !!locationError" />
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
const { levelName, categoryItems, formatStock } = useMaintenance()

const empty = (): InventoryItemInput => ({
  name: '', kind: props.kind ?? 'CONSUMABLE', stocks: [], counting: 'COUNT', quantity: 0,
  minQuantity: null, unit: null, comment: null, category: null, aircraftTypes: [], compatibleItemIds: []
})
const form = ref<InventoryItemInput>(empty())
// storage locations as edited; the key keeps the rows apart while names are typed
type StockRow = { key: number, location: string, quantity: number | null }
const stocks = ref<StockRow[]>([])
let nextKey = 0
const stockRow = (location: string, quantity: number | null): StockRow => ({ key: nextKey++, location, quantity })
const unit = ref('')
const comment = ref('')
// UInputNumber clears to null; null means "no minimum"
const minQuantity = ref<number | null>(null)
const createdTypes = ref<string[]>([])
// master data as typed; blank values are sent as null
const master = ref({ supplier: '', supplierPhone: '', supplierWebsite: '', articleNumber: '', price: null as number | null })
const saving = ref(false)
// the photo chosen (uploaded after saving) or the stored one to be removed with saving
const photoFile = ref<File | null>(null)
const photoRemoved = ref(false)
const shownPhotoId = computed(() => photoRemoved.value ? null : props.item?.photoId ?? null)

const choosePhoto = (files: File[]) => {
  const file = files[0]
  if (file) {
    photoFile.value = file
    photoRemoved.value = false
  }
}

const dropPhoto = () => {
  photoFile.value = null
  photoRemoved.value = true
}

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
  .map(other => ({ label: other.name, value: other.id, description: t(`maintenance.inventory.kinds.${other.kind}`), photoId: other.photoId ?? null })))
const typeItems = computed(() => [...new Set([
  ...props.aircraftTypes.filter(option => option.category === form.value.category).map(option => option.type),
  ...createdTypes.value, ...form.value.aircraftTypes
])].sort((a, b) => a.localeCompare(b)))

// Switching the counting starts with a sensible stock: "enough" for a level, nothing for a count (also in the locations).
const counting = computed({
  get: () => form.value.counting,
  set: (value: InventoryCounting) => {
    if (value !== form.value.counting) {
      form.value.counting = value
      form.value.quantity = value === 'LEVEL' ? 2 : 0
      stocks.value.forEach((stock) => { stock.quantity = 0 })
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
    stocks.value = (props.item?.stocks ?? []).map(stock => stockRow(stock.location, stock.quantity))
    unit.value = props.item?.unit ?? ''
    comment.value = props.item?.comment ?? ''
    minQuantity.value = props.item?.minQuantity ?? null
    master.value = {
      supplier: props.item?.supplier ?? '',
      supplierPhone: props.item?.supplierPhone ?? '',
      supplierWebsite: props.item?.supplierWebsite ?? '',
      articleNumber: props.item?.articleNumber ?? '',
      price: props.item?.price ?? null
    }
    createdTypes.value = []
    photoFile.value = null
    photoRemoved.value = false
  }
}, { immediate: true })

// the same rules as the server: digits and + ( ) / . - and spaces; a website with a host name (https:// is added when missing)
const PHONE = /^[0-9+()/ .-]*$/
const phoneError = computed(() => PHONE.test(master.value.supplierPhone) ? undefined : t('maintenance.inventory.supplierPhoneInvalid'))
const websiteError = computed(() => {
  const website = master.value.supplierWebsite.trim()
  return !website || isWebsite(website) ? undefined : t('maintenance.inventory.supplierWebsiteInvalid')
})

const stockTotal = computed(() => stocks.value.reduce((sum, stock) => sum + (stock.quantity ?? 0), 0))
// every location needs a name, each name once (ignoring case), and together they stay within the highest stock
const locationError = computed(() => {
  const names = stocks.value.map(stock => stock.location.trim().toLocaleLowerCase())
  if (names.some(name => !name)) {
    return t('maintenance.inventory.locationMissing')
  }
  if (new Set(names).size !== names.length) {
    return t('maintenance.inventory.locationTwice')
  }
  return form.value.counting === 'COUNT' && stockTotal.value > 1_000_000 ? t('maintenance.inventory.stockTooHigh') : undefined
})

// the first location takes over the stock kept without location, the last one gives it back
const addLocation = () => {
  stocks.value.push(stockRow('', stocks.value.length ? 0 : form.value.quantity ?? 0))
}
const removeLocation = (index: number) => {
  const [removed] = stocks.value.splice(index, 1)
  if (!stocks.value.length && form.value.counting === 'COUNT') {
    form.value.quantity = removed?.quantity ?? 0
  }
}

const addType = (type: string) => {
  const trimmed = type.trim()
  if (trimmed && !form.value.aircraftTypes.includes(trimmed)) {
    createdTypes.value.push(trimmed)
    form.value.aircraftTypes.push(trimmed)
  }
}

const save = async () => {
  if (!form.value.name.trim() || phoneError.value || websiteError.value || locationError.value) {
    return
  }
  saving.value = true
  const count = form.value.counting === 'COUNT'
  const body = {
    ...form.value,
    quantity: count && stocks.value.length ? stockTotal.value : form.value.quantity ?? 0,
    stocks: stocks.value.map(stock => ({ location: stock.location.trim(), quantity: count ? stock.quantity ?? 0 : 0 })),
    unit: count ? unit.value.trim() || null : null,
    minQuantity: count ? minQuantity.value : null,
    comment: comment.value.trim() || null,
    supplier: master.value.supplier.trim() || null,
    supplierPhone: master.value.supplierPhone.trim() || null,
    supplierWebsite: master.value.supplierWebsite.trim() || null,
    articleNumber: master.value.articleNumber.trim() || null,
    price: master.value.price ?? null,
    category: form.value.category,
    aircraftTypes: form.value.category ? form.value.aircraftTypes : []
  }
  const { data, error } = props.item
    ? await useAPI<InventoryItem>(`/maintenance/inventory/${props.item.id}`, { method: 'PUT', body })
    : await useAPI<InventoryItem>('/maintenance/inventory', { method: 'POST', body })

  if (error.value) {
    saving.value = false
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  let saved = data.value as InventoryItem
  // the item is saved; a photo that fails is reported, the item stays saved
  if (photoFile.value) {
    const { item, errorKey } = await uploadInventoryPhoto(saved.id, photoFile.value)
    if (errorKey) {
      toast.add({ title: t(errorKey), icon: 'i-lucide-bomb', color: 'error' })
    }
    saved = item ?? saved
  } else if (photoRemoved.value && saved.photoId) {
    const { data: withoutPhoto, error: photoError } = await useAPI<InventoryItem>(`/maintenance/inventory/${saved.id}/photo`, { method: 'DELETE' })
    if (photoError.value) {
      toast.add({ title: t('maintenance.inventory.photo.error'), icon: 'i-lucide-bomb', color: 'error' })
    }
    saved = withoutPhoto.value ?? saved
  }
  saving.value = false
  open.value = false
  emit('saved', saved)
}
</script>
