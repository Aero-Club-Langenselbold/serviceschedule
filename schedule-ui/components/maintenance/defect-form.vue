<template>
  <UModal v-model:open="open" :title="defect ? $t('maintenance.defect.edit') : $t('maintenance.defect.add')" :ui="{ content: marking ? 'sm:max-w-[120rem]' : 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="maintenance/defects#report" dialog />
    </template>
    <template #body>
      <!-- with a drawing to mark the place on: as large as the window allows; the fields beside it, below xl above it -->
      <form id="defect-form" class="grid gap-5" :class="{ 'xl:grid-cols-[minmax(0,20rem)_minmax(0,1fr)] xl:gap-8': marking }" @submit.prevent="save">
        <div class="grid min-w-0 content-start gap-5" :class="{ 'md:max-xl:grid-cols-2': marking }">
          <!-- the defect book reports for any aircraft or equipment, the board page for its own -->
          <UFormField v-if="!defect && !aircraftId" :label="$t('maintenance.defect.aircraft')" required>
            <USelect v-model="chosenAircraft" :items="aircraftItems" :placeholder="$t('maintenance.defect.aircraftPlaceholder')" class="w-full" data-aircraft-select />
          </UFormField>
          <UFormField :label="$t('maintenance.defect.title')" required>
            <UInput v-model="form.title" :placeholder="$t('maintenance.defect.titlePlaceholder')" class="w-full" autofocus />
          </UFormField>
          <UFormField v-if="classifications.length || classificationId !== NO_SELECTION" :label="$t('maintenance.classification.name')" :help="$t('maintenance.classification.hint')">
            <USelect v-model="classificationId" :items="classificationItems(defect?.classification)" class="w-full" data-defect-classification />
          </UFormField>
          <UFormField :label="$t('maintenance.priority.name')">
            <USelect v-model="form.priority" :items="priorityItems" class="w-full" data-defect-priority />
          </UFormField>
          <UFormField :label="$t('maintenance.defect.description')">
            <UTextarea v-model="description" :rows="3" autoresize class="w-full" :placeholder="$t('maintenance.defect.descriptionPlaceholder')" />
          </UFormField>
          <UFormField v-if="canManageMaintenance" :label="$t('maintenance.defect.assignees')" :help="$t('maintenance.defect.assigneesHint')">
            <USelectMenu
              v-model="assigneeIds" :items="userItems" value-key="value" multiple class="w-full"
              :placeholder="$t('maintenance.defect.assigneesPlaceholder')" data-assignee-select
            />
          </UFormField>
          <!-- new defects: photos are uploaded once it is saved; afterwards they are managed in the detail -->
          <MaintenancePhotoQueue v-if="!defect" v-model="photos" />
        </div>
        <!-- new defects only: afterwards every member changes the place in the detail -->
        <fieldset v-if="marking && locations.schema.value" class="min-w-0 space-y-2 xl:sticky xl:top-0 xl:self-start" data-defect-location>
          <legend class="text-sm font-medium text-highlighted">{{ $t('maintenance.schema.location.optional') }}</legend>
          <MaintenanceDefectLocationPicker v-model="location" :schema="locations.schema.value" :others="locations.others.value" :name="locations.name.value" />
        </fieldset>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="defect-form" :label="$t('common.save')" :loading="saving" :disabled="!canSave" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Aircraft, Defect, DefectDetail, DefectInput, DefectLocation, Person } from '~/types/maintenance'
import { NO_SELECTION } from '~/composables/useMaintenance'

/** Reports a defect (for aircraftId, or for one chosen from aircraft) or edits one; maintenance administrators also assign it. */
const props = defineProps<{ aircraftId?: string | null, aircraft?: Aircraft[], defect?: Defect | null }>()
const emit = defineEmits<{ saved: [detail: DefectDetail] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { priorityItems, groupedAircraftItems } = useMaintenance()
const { canManageMaintenance } = storeToRefs(useUserStore())
const { classifications, load: loadClassifications, classificationItems, presetPriority } = useDefectClassifications()
// choosing a classification presets the priority, which can still be changed afterwards
const classificationId = ref<string>(NO_SELECTION)
// opening a defect sets its classification without touching its priority
let keepPriority = false
watch(classificationId, (id) => {
  const priority = presetPriority(id)
  if (keepPriority) {
    keepPriority = false
  } else if (priority) {
    form.value.priority = priority
  }
})

const form = ref<Omit<DefectInput, 'assigneeIds'>>({ title: '', description: null, priority: 'NORMAL' })
const description = ref('')
const chosenAircraft = ref<string | undefined>(undefined)
const assigneeIds = ref<string[]>([])
const users = ref<Person[]>([])
const saving = ref(false)
const photos = ref<File[]>([])
const { uploadPhotos } = useDefectPhotos()
const location = ref<DefectLocation | null>(null)
const locations = useDefectLocations()
const marking = computed(() => !props.defect && !!locations.schema.value)

const aircraftItems = computed(() => groupedAircraftItems(props.aircraft ?? [], item => ({ label: `${item.registration} · ${item.type}`, value: item.id })))
const userItems = computed(() => users.value.map(user => ({ label: user.name ?? '', value: user.id })))
const targetAircraft = computed(() => props.aircraftId ?? chosenAircraft.value)
const canSave = computed(() => !!form.value.title.trim() && (!!props.defect || !!targetAircraft.value))

const loadUsers = async () => {
  if (!canManageMaintenance.value || users.value.length) {
    return
  }
  const { data } = await useAPI<Person[]>('/maintenance/defects/assignable-users', { method: 'GET' })
  users.value = data.value ?? []
}

watch(open, (isOpen) => {
  if (isOpen) {
    form.value = { title: props.defect?.title ?? '', description: null, priority: props.defect?.priority ?? 'NORMAL' }
    const opened = props.defect?.classification?.id ?? NO_SELECTION
    keepPriority = opened !== classificationId.value
    classificationId.value = opened
    loadClassifications()
    description.value = props.defect?.description ?? ''
    chosenAircraft.value = props.aircraft?.length === 1 ? props.aircraft[0]!.id : undefined
    assigneeIds.value = props.defect?.assignees.map(person => person.id) ?? []
    photos.value = []
    location.value = null
    loadUsers()
  }
}, { immediate: true })

// the drawing of the aircraft the defect is reported for (a place on another one makes no sense)
watch([open, targetAircraft], ([isOpen, aircraftId], previous) => {
  if (isOpen && !props.defect) {
    if (aircraftId !== previous?.[1]) {
      location.value = null
    }
    locations.load(aircraftId, props.aircraft ?? [])
  }
}, { immediate: true })

const save = async () => {
  if (!canSave.value) {
    return
  }
  saving.value = true
  // only maintenance administrators send assignees, for everybody else null keeps them
  const body: DefectInput = {
    ...form.value, description: description.value, assigneeIds: canManageMaintenance.value ? assigneeIds.value : null,
    classificationId: classificationId.value === NO_SELECTION ? null : classificationId.value,
    ...(props.defect ? {} : { location: location.value })
  }
  const { data, error } = props.defect
    ? await useAPI<DefectDetail>(`/maintenance/defects/${props.defect.id}`, { method: 'PUT', body })
    : await useAPI<DefectDetail>(`/maintenance/aircraft/${targetAircraft.value}/defects`, { method: 'POST', body })

  if (error.value) {
    saving.value = false
    toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  let saved = data.value as DefectDetail
  if (!props.defect && photos.value.length) {
    saved = await uploadPhotos(saved.defect.id, photos.value) ?? saved
  }
  saving.value = false
  open.value = false
  emit('saved', saved)
}
</script>
