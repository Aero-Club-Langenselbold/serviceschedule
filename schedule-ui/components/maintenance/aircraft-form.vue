<template>
  <UModal v-model:open="open" :title="aircraft ? $t('maintenance.aircraft.edit') : $t('maintenance.aircraft.add')" :ui="{ content: hasSchema ? 'sm:max-w-7xl' : 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="maintenance/overview#create" dialog />
    </template>
    <template #body>
      <!-- with the schema: its drawing beside everything else, below lg underneath -->
      <div class="grid gap-5" :class="{ 'lg:grid-cols-[minmax(0,22rem)_minmax(0,1fr)] lg:gap-8': hasSchema }">
        <div class="min-w-0">
          <form id="aircraft-form" class="space-y-5" @submit.prevent="save">
            <UFormField :label="$t('maintenance.aircraft.category')" required>
              <USelect v-model="form.category" :items="categoryItems" class="w-full" data-testid="aircraft-category" />
            </UFormField>
            <div class="grid gap-4 sm:grid-cols-2">
              <UFormField :label="isAircraft ? $t('maintenance.aircraft.type') : $t('maintenance.aircraft.equipmentType')" required>
                <UInput v-model="form.type" :placeholder="typePlaceholder" class="w-full" autofocus />
              </UFormField>
              <UFormField :label="isAircraft ? $t('maintenance.aircraft.registration') : $t('maintenance.aircraft.name')" required :error="registrationError ?? undefined">
                <UInput v-model="form.registration" :placeholder="registrationPlaceholder" class="w-full" />
              </UFormField>
            </div>
            <p class="text-xs text-muted">{{ $t('maintenance.aircraft.scheduleHint') }}</p>
            <p v-if="!aircraft" class="text-xs text-muted" data-media-after-save>{{ $t('maintenance.aircraft.mediaAfterSave') }}</p>
          </form>
          <!-- stored at once, apart from the form: it may hold a form of its own -->
          <template v-if="aircraft">
            <USeparator class="my-5" />
            <MaintenanceAircraftMedia :aircraft="aircraft" :category="form.category" @changed="emit('changed', $event)" />
          </template>
        </div>
        <MaintenanceAircraftSchemaForm v-if="aircraft && hasSchema" :aircraft="aircraft" class="min-w-0" @changed="emit('changed', $event)" />
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="aircraft-form" :label="$t('common.save')" :loading="saving" :disabled="!valid" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Aircraft, AircraftInput } from '~/types/maintenance'

const props = defineProps<{ aircraft?: Aircraft | null }>()
const emit = defineEmits<{ saved: [aircraft: Aircraft], changed: [aircraft: Aircraft] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { categoryItems } = useMaintenance()
const { uses } = useClubsStore()

const empty = (): AircraftInput => ({ category: 'AIRCRAFT', type: '', registration: '' })
const form = ref<AircraftInput>(empty())
const saving = ref(false)
const registrationError = ref<string | null>(null)

watch(open, (isOpen) => {
  if (isOpen) {
    form.value = props.aircraft
      ? { category: props.aircraft.category, type: props.aircraft.type, registration: props.aircraft.registration }
      : empty()
    registrationError.value = null
  }
}, { immediate: true })

// vehicles and other equipment have a model and a name instead of an aircraft type and a registration
const isAircraft = computed(() => form.value.category === 'AIRCRAFT')
// defects are marked on it, so only with the defect book; only saved aircraft are drawn
const hasSchema = computed(() => uses('DEFECTS') && props.aircraft?.category === 'AIRCRAFT' && isAircraft.value)
const typePlaceholder = computed(() => isAircraft.value
  ? t('maintenance.aircraft.typePlaceholder')
  : t(`maintenance.aircraft.equipmentTypePlaceholder.${form.value.category}`))
const registrationPlaceholder = computed(() => isAircraft.value
  ? t('maintenance.aircraft.registrationPlaceholder')
  : t(`maintenance.aircraft.namePlaceholder.${form.value.category}`))

const valid = computed(() => !!form.value.type.trim() && !!form.value.registration.trim())

const save = async () => {
  if (!valid.value) {
    return
  }
  saving.value = true
  registrationError.value = null
  const body = { ...form.value }
  const { data, error } = props.aircraft
    ? await useAPI<Aircraft>(`/maintenance/aircraft/${props.aircraft.id}`, { method: 'PUT', body })
    : await useAPI<Aircraft>('/maintenance/aircraft', { method: 'POST', body })
  saving.value = false

  if (error.value) {
    if (error.value.statusCode === 409) {
      registrationError.value = t('maintenance.aircraft.exists')
    } else {
      toast.add({ title: t('maintenance.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    }
    return
  }
  open.value = false
  emit('saved', data.value as Aircraft)
}
</script>
