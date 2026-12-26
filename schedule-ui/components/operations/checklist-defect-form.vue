<template>
  <UModal v-model:open="open" :title="$t('operations.defect.title')" :description="detail.checklist.registration" :ui="{ content: locations.schema.value ? 'sm:max-w-[120rem]' : 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="operations/checklists#defect" dialog />
    </template>
    <template #body>
      <!-- with a drawing to mark the place on: as large as the window allows; the fields beside it, below xl above it -->
      <form id="checklist-defect-form" class="grid gap-5" :class="{ 'xl:grid-cols-[minmax(0,20rem)_minmax(0,1fr)] xl:gap-8': locations.schema.value }" @submit.prevent="save">
        <div class="grid min-w-0 content-start gap-5" :class="{ 'md:max-xl:grid-cols-2': locations.schema.value }">
          <UFormField :label="$t('operations.defect.point')" :help="$t('operations.defect.pointHint')">
            <USelect v-model="pointId" :items="pointItems" class="w-full" data-defect-point />
          </UFormField>
          <UFormField :label="$t('maintenance.defect.title')" required>
            <UInput v-model="form.title" :placeholder="$t('maintenance.defect.titlePlaceholder')" class="w-full" autofocus data-defect-title />
          </UFormField>
          <UFormField v-if="classifications.length || classificationId !== NO_SELECTION" :label="$t('maintenance.classification.name')" :help="$t('maintenance.classification.hint')">
            <USelect v-model="classificationId" :items="classificationItems(null)" class="w-full" data-defect-classification />
          </UFormField>
          <UFormField :label="$t('maintenance.priority.name')">
            <USelect v-model="form.priority" :items="priorityItems" class="w-full" data-defect-priority />
          </UFormField>
          <UFormField :label="$t('maintenance.defect.description')">
            <UTextarea v-model="form.description" :rows="3" autoresize class="w-full" :placeholder="$t('maintenance.defect.descriptionPlaceholder')" />
          </UFormField>
          <MaintenancePhotoQueue v-model="photos" />
          <p class="text-sm text-muted">{{ $t('operations.defect.hint') }}</p>
        </div>
        <fieldset v-if="locations.schema.value" class="min-w-0 space-y-2 xl:sticky xl:top-0 xl:self-start" data-defect-location>
          <legend class="text-sm font-medium text-highlighted">{{ $t('maintenance.schema.location.optional') }}</legend>
          <MaintenanceDefectLocationPicker v-model="location" :schema="locations.schema.value" :others="locations.others.value" :name="locations.name.value" />
        </fieldset>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="checklist-defect-form" :label="$t('operations.defect.submit')" :loading="saving" :disabled="!form.title.trim()" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { DefectDetail, DefectLocation, DefectPriority } from '~/types/maintenance'
import type { ChecklistDetail } from '~/types/operations'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * Reports a defect of the aircraft of a checklist to the defect book. With a checklist item it is reported from the item,
 * which is then checked as not OK; without one it is an ordinary defect of the aircraft and the checklist stays as it is.
 * saved: the checklist as it is now (unchanged without item).
 */
const props = defineProps<{ detail: ChecklistDetail, todayPath?: string }>()
const emit = defineEmits<{ saved: [detail: ChecklistDetail], outdated: [] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { priorityItems } = useMaintenance()
const { uses } = useClubsStore()
const { classifications, load: loadClassifications, classificationItems, presetPriority } = useDefectClassifications()
// choosing a classification presets the priority, which can still be changed afterwards
const classificationId = ref<string>(NO_SELECTION)
watch(classificationId, (id) => {
  const priority = presetPriority(id)
  if (priority) {
    form.value.priority = priority
  }
})

const form = ref<{ title: string, description: string, priority: DefectPriority }>({ title: '', description: '', priority: 'NORMAL' })
// the item the defect is about; items that already reported one cannot report another
const pointId = ref<string>(NO_SELECTION)
const pointItems = computed(() => [
  { label: t('operations.defect.noPoint'), value: NO_SELECTION },
  ...props.detail.items.filter(point => !point.defect).map(point => ({ label: `${point.position + 1}. ${point.text}`, value: point.id }))
])
const point = computed(() => props.detail.items.find(candidate => candidate.id === pointId.value) ?? null)
const saving = ref(false)
const photos = ref<File[]>([])
const { uploadPhotos } = useDefectPhotos()
const location = ref<DefectLocation | null>(null)
const locations = useDefectLocations()

watch(open, (isOpen) => {
  if (isOpen) {
    // most likely the item just checked as not OK
    pointId.value = props.detail.items.find(candidate => candidate.result === 'NOT_OK' && !candidate.defect)?.id ?? NO_SELECTION
    form.value = { title: '', description: point.value?.comment ?? '', priority: 'NORMAL' }
    classificationId.value = NO_SELECTION
    loadClassifications()
    photos.value = []
    location.value = null
    if (uses('DEFECTS')) {
      locations.load(props.detail.checklist.aircraftId)
    }
  }
}, { immediate: true })

// the comment of the item is a good start for the description, as long as nothing else was typed
watch(point, (chosen, before) => {
  if (!form.value.description.trim() || form.value.description === (before?.comment ?? '')) {
    form.value.description = chosen?.comment ?? ''
  }
})

const save = async () => {
  if (!form.value.title.trim()) {
    return
  }
  saving.value = true
  const body = { ...form.value, assigneeIds: null, classificationId: classificationId.value === NO_SELECTION ? null : classificationId.value, location: location.value }
  const chosen = point.value
  let detail = props.detail
  let defectId: string | undefined
  if (chosen) {
    // a checklist not started yet is started by the defect of its first item
    const path = props.detail.checklist.id
      ? `/operations/checklists/${props.detail.checklist.id}/items/${chosen.id}/defect`
      : `${props.todayPath}/items/${chosen.position}/defect`
    const { data, error } = await useAPI<ChecklistDetail>(path, { method: 'POST', body })
    if (error.value?.statusCode === 409 && !props.detail.checklist.id) {
      saving.value = false
      toast.add({ title: t('operations.checklist.startedMeanwhile'), icon: 'i-lucide-info', color: 'warning' })
      open.value = false
      emit('outdated')
      return
    }
    if (error.value) {
      saving.value = false
      toast.add({ title: t('operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
      return
    }
    detail = data.value as ChecklistDetail
    // the item now names the defect it reported
    defectId = detail.items.find(candidate => candidate.id === chosen.id)?.defect?.id
  } else {
    const { data, error } = await useAPI<DefectDetail>(`/maintenance/aircraft/${props.detail.checklist.aircraftId}/defects`, { method: 'POST', body })
    if (error.value) {
      saving.value = false
      toast.add({ title: t('operations.saveError'), icon: 'i-lucide-bomb', color: 'error' })
      return
    }
    defectId = (data.value as DefectDetail).defect.id
  }
  if (defectId && photos.value.length) {
    await uploadPhotos(defectId, photos.value)
  }
  saving.value = false
  toast.add({ title: t('operations.defect.reported'), icon: 'i-lucide-circle-check', color: 'primary' })
  open.value = false
  emit('saved', detail)
}
</script>
