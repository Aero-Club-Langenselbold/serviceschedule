<template>
  <UModal v-model:open="open" :title="entry ? $t('maintenance.logbook.edit') : $t('maintenance.logbook.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="maintenance/logbook#create" dialog />
    </template>
    <template #body>
      <form id="logbook-form" class="space-y-5" data-logbook-form @submit.prevent="save">
        <div class="grid gap-4 sm:grid-cols-2">
          <UFormField :label="$t('maintenance.logbook.aircraft')" :required="!incident" :help="incident ? undefined : $t('maintenance.logbook.noAircraftHint')" class="sm:col-span-2">
            <USelect
              v-model="aircraftChoice" :items="aircraftItems" :placeholder="$t('maintenance.defect.aircraftPlaceholder')" class="w-full"
              data-logbook-aircraft
            />
          </UFormField>
          <UFormField :label="$t('maintenance.logbook.date')" :error="futureDate ? $t('maintenance.logbook.futureDate') : undefined" required>
            <UInput v-model="form.date" type="date" :max="today" class="w-full" data-logbook-date />
          </UFormField>
          <UFormField :label="$t('maintenance.logbook.kind')" required>
            <USelect v-model="form.kind" :items="kindItems" class="w-full" data-logbook-kind />
          </UFormField>
        </div>

        <UFormField :label="$t('maintenance.logbook.summary')" required>
          <UInput v-model="form.summary" :maxlength="200" :placeholder="$t('maintenance.logbook.summaryPlaceholder')" class="w-full" data-logbook-summary />
        </UFormField>
        <UFormField :label="$t('maintenance.logbook.details')">
          <UTextarea v-model="details" :rows="3" autoresize class="w-full" :placeholder="$t('maintenance.logbook.detailsPlaceholder')" data-logbook-details />
        </UFormField>

        <UFormField :label="$t('maintenance.logbook.performers')" :help="$t('maintenance.logbook.performersHint')" required>
          <USelectMenu
            v-model="form.performerIds" :items="peopleItems" value-key="value" multiple class="w-full"
            :placeholder="$t('maintenance.logbook.performersPlaceholder')" data-logbook-performers
          />
        </UFormField>

        <!-- material of the inventory; what an entry has stays in it when the club does not use the inventory any more -->
        <section v-if="uses('INVENTORY') || materials.length" class="space-y-2">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h3 class="text-sm font-medium text-highlighted">{{ $t('maintenance.logbook.materials') }}</h3>
            <USelectMenu
              v-if="uses('INVENTORY')" v-model="materialToAdd" :items="itemChoices" value-key="value" class="w-full sm:w-72" :placeholder="$t('maintenance.logbook.addMaterial')"
              :search-input="{ placeholder: $t('maintenance.inventory.search') }" icon="i-lucide-package-plus" :disabled="!form.aircraftId && !incident" data-add-material
            >
              <template #item-leading="{ item }">
                <MaintenanceInventoryThumbnail :item-id="item.value" :photo-id="item.photoId" />
              </template>
            </USelectMenu>
          </div>
          <p v-if="uses('INVENTORY')" class="text-xs text-muted">{{ $t('maintenance.logbook.materialHint') }}</p>
          <ul v-if="materials.length" class="divide-y divide-default rounded-lg border border-default" data-materials>
            <li v-for="(line, index) in materials" :key="line.id ?? line.itemId ?? index" class="flex flex-wrap items-center gap-3 px-3 py-2" data-material>
              <span class="min-w-0 flex-1">
                <span class="block truncate font-medium text-highlighted">{{ line.name }}</span>
                <span v-if="!line.counting" class="text-xs text-muted">{{ $t('maintenance.logbook.itemDeleted') }}</span>
                <span v-else-if="line.counting === 'LEVEL'" class="text-xs text-muted">{{ $t('maintenance.logbook.levelOnly') }}</span>
              </span>
              <span v-if="line.counting === 'COUNT'" class="flex items-center gap-2">
                <UInputNumber v-model="line.quantity" :min="1" :max="1000000" size="sm" class="w-32" :aria-label="$t('maintenance.logbook.quantityOf', { name: line.name })" data-material-quantity />
                <span v-if="line.unit" class="text-sm text-muted">{{ line.unit }}</span>
              </span>
              <span v-else-if="!line.counting && line.quantity" class="text-sm text-muted">{{ line.quantity }} {{ line.unit ?? '' }}</span>
              <UButton icon="i-lucide-x" color="neutral" variant="ghost" size="sm" :aria-label="$t('maintenance.logbook.removeMaterial', { name: line.name })" data-remove-material @click="materials.splice(index, 1)" />
            </li>
          </ul>
        </section>

        <!-- defects of the aircraft; without defect book the links of the entry stay as they are -->
        <UFormField v-if="uses('DEFECTS') && (form.aircraftId || !incident)" :label="$t('maintenance.logbook.defects')" :help="form.aircraftId ? $t('maintenance.logbook.defectsHint') : $t('maintenance.logbook.chooseAircraftFirst')">
          <USelectMenu
            v-model="form.defectIds" :items="defectItems" value-key="value" multiple class="w-full" :disabled="!form.aircraftId"
            :placeholder="$t('maintenance.logbook.defectsPlaceholder')" data-logbook-defects
          />
        </UFormField>
        <UCheckbox
          v-if="hasOpenDefect" v-model="form.markDefectsDone" :label="$t('maintenance.logbook.markDefectsDone')"
          :description="$t('maintenance.logbook.markDefectsDoneHint')" data-mark-defects-done
        />

        <!-- photos are uploaded once the entry is saved -->
        <section class="space-y-2">
          <div class="flex flex-wrap items-center justify-between gap-2">
            <h3 class="text-sm font-medium text-highlighted">{{ $t('maintenance.logbook.photos') }}</h3>
            <PhotoPicker :label="$t('maintenance.logbook.addPhotos')" data-pick-photos @files="photos.push(...$event)" />
          </div>
          <p v-if="entry?.photos.length" class="text-xs text-muted">{{ $t('maintenance.logbook.photosSaved', entry.photos.length) }}</p>
          <ul v-if="photos.length" class="flex flex-wrap gap-2" data-queued-photos>
            <li v-for="(photo, index) in photos" :key="index">
              <UBadge color="neutral" variant="subtle" class="gap-1">
                <UIcon name="i-lucide-image" class="size-3.5" />{{ photo.name }}
                <UButton icon="i-lucide-x" color="neutral" variant="link" size="xs" class="p-0" :aria-label="$t('winch.photos.delete')" @click="photos.splice(index, 1)" />
              </UBadge>
            </li>
          </ul>
        </section>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="logbook-form" :label="$t('common.save')" :loading="saving" :disabled="!canSave" data-save-logbook />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import { NO_SELECTION } from '~/composables/useMaintenance'
import type { Aircraft, Defect, InventoryCounting, InventoryItem, LogbookEntry, LogbookEntryInput, LogbookKind, Person } from '~/types/maintenance'

type MaterialLine = { id: string | null, itemId: string | null, name: string, unit: string | null, counting: InventoryCounting | null, quantity: number | null }

/**
 * Writes or edits a logbook entry. The preset values (aircraft, defect) come from the page, e.g. when documenting a
 * defect from the defect book. Photos chosen here are uploaded right after saving.
 */
const props = defineProps<{ aircraft: Aircraft[], entry?: LogbookEntry | null, aircraftId?: string | null, defectId?: string | null }>()
const emit = defineEmits<{ saved: [entry: LogbookEntry] }>()
const open = defineModel<boolean>('open', { default: false })

const KINDS: LogbookKind[] = ['MAINTENANCE', 'REPAIR', 'INCIDENT']

const { t } = useI18n()
const toast = useToast()
const { uses } = useClubsStore()
const { isDefectOpen, defectStatusLabel, groupedAircraftItems } = useMaintenance()
const { uploadPhotos } = useLogbookPhotos()

const today = localDay()

const form = ref<Omit<LogbookEntryInput, 'details' | 'materials' | 'version'>>({
  aircraftId: '', date: today, kind: 'MAINTENANCE', summary: '', performerIds: [], defectIds: [], markDefectsDone: false
})
const details = ref('')
const materials = ref<MaterialLine[]>([])
const photos = ref<File[]>([])
const people = ref<Person[]>([])
const items = ref<InventoryItem[]>([])
const defects = ref<Defect[]>([])
const materialToAdd = ref<string | undefined>(undefined)
const saving = ref(false)

const chosenAircraft = computed(() => props.aircraft.find(item => item.id === form.value.aircraftId))
// incidents may be written without equipment (NO_SELECTION), every other kind needs it
const incident = computed(() => form.value.kind === 'INCIDENT')
const aircraftItems = computed(() => [
  ...(incident.value ? [[{ label: t('maintenance.logbook.noAircraft'), value: NO_SELECTION }]] : []),
  ...groupedAircraftItems(props.aircraft, item => ({ label: `${item.registration} · ${item.type}`, value: item.id }))
])
const aircraftChoice = computed({
  get: () => form.value.aircraftId || (incident.value ? NO_SELECTION : undefined),
  set: (value: string | undefined) => { form.value.aircraftId = !value || value === NO_SELECTION ? '' : value }
})
const kindItems = computed(() => KINDS.map(kind => ({ label: t(`maintenance.logbook.kinds.${kind}`), value: kind })))
const peopleItems = computed(() => {
  const known = people.value.map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id }))
  // people of the entry that are no longer offered (deleted users) stay selectable as they are
  const missing = (props.entry?.performers ?? []).filter(person => !people.value.some(known => known.id === person.id))
    .map(person => ({ label: person.name ?? t('common.unknownUser'), value: person.id }))
  return [...known, ...missing]
})

/** Items of the inventory that fit the aircraft (spare parts: its category and types, no types = all of the category) and are not listed yet. */
const itemChoices = computed(() => items.value
  .filter(item => itemFits(item, chosenAircraft.value))
  .filter(item => !materials.value.some(line => line.itemId === item.id))
  .map(item => ({ label: item.name, value: item.id, photoId: item.photoId ?? null })))

/** Defects of the aircraft that are not signed off, and the ones already linked. */
const defectItems = computed(() => defects.value
  .filter(defect => !defect.signedAt || form.value.defectIds.includes(defect.id))
  .map(defect => ({ label: `${defect.title} (${defectStatusLabel(defect)})`, value: defect.id })))
const hasOpenDefect = computed(() => defects.value.some(defect => form.value.defectIds.includes(defect.id) && !defect.signedAt && isDefectOpen(defect)))

const futureDate = computed(() => !!form.value.date && form.value.date > today)
const canSave = computed(() => (!!form.value.aircraftId || incident.value) && !!form.value.date && !futureDate.value && !!form.value.summary.trim()
  && form.value.performerIds.length > 0 && materials.value.every(line => line.counting !== 'COUNT' || (line.quantity ?? 0) >= 1))

watch(materialToAdd, (itemId) => {
  const item = items.value.find(candidate => candidate.id === itemId)
  if (item) {
    const counted = item.counting === 'COUNT'
    materials.value.push({ id: null, itemId: item.id, name: item.name, unit: counted ? item.unit : null, counting: item.counting, quantity: counted ? 1 : null })
  }
  nextTick(() => { materialToAdd.value = undefined })
})

const loadDefects = async (aircraftId: string) => {
  if (!uses('DEFECTS')) {
    return
  }
  const { data } = await useAPI<Defect[]>(`/maintenance/defects?aircraftId=${aircraftId}`, { method: 'GET' })
  defects.value = data.value ?? []
}

// another aircraft: its defects are offered and the links to the defects of the former one are dropped
watch(() => form.value.aircraftId, (aircraftId, before) => {
  if (before && aircraftId !== before) {
    form.value.defectIds = []
  }
  defects.value = []
  if (aircraftId) {
    loadDefects(aircraftId)
  }
})

const loadChoices = async () => {
  const [peopleResult, itemResult] = await Promise.all([
    useAPI<Person[]>('/maintenance/logbook/people', { method: 'GET' }),
    uses('INVENTORY') ? useAPI<InventoryItem[]>('/maintenance/inventory', { method: 'GET' }) : null
  ])
  people.value = peopleResult.data.value ?? []
  items.value = itemResult?.data.value ?? []
}

watch(open, (isOpen) => {
  if (!isOpen) {
    return
  }
  const entry = props.entry
  const presetAircraft = entry ? entry.aircraftId ?? '' : props.aircraftId ?? (props.aircraft.length === 1 ? props.aircraft[0]!.id : '')
  form.value = {
    aircraftId: '',
    date: entry?.date ?? today,
    kind: entry?.kind ?? (props.defectId ? 'REPAIR' : 'MAINTENANCE'),
    summary: entry?.summary ?? '',
    // nobody is preset: who did the work is chosen deliberately
    performerIds: entry ? entry.performers.map(person => person.id) : [],
    defectIds: [],
    markDefectsDone: false
  }
  details.value = entry?.details ?? ''
  materials.value = (entry?.materials ?? []).map(line => ({ ...line }))
  photos.value = []
  // set after the reset so the watcher loads the defects without dropping the preset ones
  nextTick(() => {
    form.value.aircraftId = presetAircraft
    form.value.defectIds = entry ? entry.defects.map(defect => defect.id) : (props.defectId ? [props.defectId] : [])
  })
  loadChoices()
}, { immediate: true })


const save = async () => {
  if (!canSave.value) {
    return
  }
  saving.value = true
  const body: LogbookEntryInput = {
    ...form.value,
    aircraftId: form.value.aircraftId || null,
    summary: form.value.summary.trim(),
    details: details.value.trim() || null,
    materials: materials.value.map(line => ({ id: line.id, itemId: line.id ? null : line.itemId, quantity: line.counting === 'COUNT' ? line.quantity : null })),
    markDefectsDone: hasOpenDefect.value && form.value.markDefectsDone,
    version: props.entry?.version ?? null
  }
  const { data, error } = props.entry
    ? await useAPI<LogbookEntry>(`/maintenance/logbook/${props.entry.id}`, { method: 'PUT', body })
    : await useAPI<LogbookEntry>('/maintenance/logbook', { method: 'POST', body })

  if (error.value) {
    saving.value = false
    toast.add({ title: t(error.value.statusCode === 409 ? 'maintenance.conflict' : 'maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  let saved = data.value as LogbookEntry
  await uploadPhotos(saved.id, photos.value, (updated) => { saved = updated })
  saving.value = false
  open.value = false
  emit('saved', saved)
}
</script>
