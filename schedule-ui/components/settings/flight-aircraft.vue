<template>
  <section class="space-y-4 rounded-xl border border-default bg-default p-4" data-flight-aircraft>
    <Messages v-if="errorMessage" :error-message="errorMessage" :success-message="null" />
    <p v-if="aircraft && !aircraft.length" class="text-muted" data-no-aircraft>{{ $t('flightPrep.aircraft.none') }}</p>
    <ul v-else-if="aircraft" class="divide-y divide-default">
      <li v-for="item in aircraft" :key="item.id" class="flex items-center gap-2 py-2" :data-aircraft="item.id">
        <div class="min-w-0 flex-1">
          <p class="font-medium text-highlighted wrap-anywhere">{{ item.registration }} · {{ item.type }}</p>
          <p class="text-sm text-muted">{{ [item.glideRatio === null ? null : `${$t('flightPrep.aircraft.glideRatio')} ${item.glideRatio.toLocaleString($t('app.dateLocale'))}`, $t(item.deviations.length ? 'flightPrep.aircraft.withDeviations' : 'flightPrep.aircraft.withoutDeviations')].filter(Boolean).join(' · ') }}</p>
        </div>
        <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('common.edit')" data-edit-flight-aircraft @click="edit(item)" />
        <ConfirmationDialog
          variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class="" :tooltip="$t('common.delete')" :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')"
          :modal-title="$t('flightPrep.aircraft.deleteConfirm', { name: item.registration })" :on-confirm="() => remove(item)"
        />
      </li>
    </ul>
    <div class="flex flex-wrap gap-2">
      <UButton icon="i-lucide-plus" :label="$t('flightPrep.aircraft.add')" :disabled="!aircraft" data-add-flight-aircraft @click="edit(null)" />
      <UDropdownMenu v-if="equipment.length" :items="equipment"><UButton color="neutral" variant="outline" icon="i-lucide-copy-plus" trailing-icon="i-lucide-chevron-down" :label="$t('flightPrep.aircraft.takeOver')" data-take-over /></UDropdownMenu>
    </div>

    <UModal v-model:open="open" :title="$t(form.id ? 'flightPrep.aircraft.edit' : 'flightPrep.aircraft.add')" :description="$t('flightPrep.aircraft.formHint')" :ui="{ content: 'sm:max-w-2xl' }">
      <template #actions><HelpButton topic="operations/flight-preparation-settings#aircraft" dialog /></template>
      <template #body>
        <form id="flight-aircraft" class="space-y-4" novalidate data-flight-aircraft-form @submit.prevent="save">
          <Messages v-if="formError" :error-message="formError" :success-message="null" />
          <div class="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <UFormField :label="$t('flightPrep.aircraft.type')" required><UInput v-model="form.type" maxlength="100" class="w-full" data-form-type /></UFormField>
            <UFormField :label="$t('flightPrep.aircraft.registration')" required><UInput v-model="form.registration" maxlength="20" class="w-full" data-form-registration /></UFormField>
            <FlightPrepNumberField v-for="field in AIRCRAFT_FIELDS" :key="field.key" v-model="form[field.key]" v-bind="field.limits" :label="$t(`flightPrep.aircraft.${field.key}`)" :data-form-field="field.key" />
          </div>
          <fieldset class="space-y-2">
            <legend class="font-medium text-highlighted">{{ $t('flightPrep.aircraft.deviations') }}</legend>
            <p class="text-sm text-muted">{{ $t('flightPrep.aircraft.deviationsHint') }}</p>
            <div v-for="(row, index) in form.deviations" :key="index" class="flex items-end gap-2" :data-deviation="index">
              <FlightPrepNumberField v-model="row.heading" whole :label="$t('flightPrep.sheet.magneticHeading')" :max="360" unit="°" class="flex-1" />
              <FlightPrepNumberField v-model="row.deviation" :label="$t('flightPrep.sheet.deviation')" :min="-90" :max="90" unit="°" class="flex-1" />
              <UButton color="error" variant="ghost" icon="i-lucide-x" :aria-label="$t('flightPrep.aircraft.removeDeviation')" @click="form.deviations.splice(index, 1)" />
            </div>
            <div class="flex flex-wrap gap-2">
              <UButton size="sm" color="neutral" variant="outline" icon="i-lucide-plus" :label="$t('flightPrep.aircraft.addDeviation')" :disabled="form.deviations.length >= 36" data-add-deviation @click="form.deviations.push({ heading: null, deviation: null })" />
              <UButton v-if="!form.deviations.length" size="sm" color="neutral" variant="outline" :label="$t('flightPrep.aircraft.everyThirty')" data-every-thirty @click="form.deviations = Array.from({ length: 12 }, (_, index) => ({ heading: index * 30, deviation: null }))" />
            </div>
            <p v-if="duplicate" class="text-sm text-error" role="alert">{{ $t('flightPrep.aircraft.duplicateHeading') }}</p>
          </fieldset>
        </form>
      </template>
      <template #footer>
        <UButton type="submit" form="flight-aircraft" :label="$t('common.save')" :loading="saving" :disabled="saving || duplicate || !form.type.trim() || !form.registration.trim()" data-save-flight-aircraft />
        <UButton color="neutral" variant="ghost" :label="$t('common.cancel')" @click="open = false" />
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import type { PrepAircraft } from '~/types/flight-preparation'

/** The aircraft the members choose in the course calculation, with their speeds and deviation tables. */
type Form = Omit<PrepAircraft, 'id' | 'version' | 'deviations'> & { id: string | null, version: number | null, deviations: { heading: number | null, deviation: number | null }[] }

const { t } = useI18n()
const { uses } = useClubsStore()

const aircraft = ref<PrepAircraft[] | null>(null)
const all = ref<{ category: string, type: string, registration: string }[]>([])
const errorMessage = ref<string | null>(null)
const formError = ref<string | null>(null)
const open = ref(false)
const saving = ref(false)

const emptyForm = (): Form => ({ id: null, version: null, type: '', registration: '', glideRatio: null, glideSpeed: null, minSink: null, minSinkSpeed: null, climb: null, climbSpeed: null, cruiseSpeed: null, deviations: [] })
const form = ref<Form>(emptyForm())

const duplicate = computed(() => {
  const headings = form.value.deviations.map(row => row.heading).filter(heading => heading !== null).map(normalizeCourse)
  return new Set(headings).size < headings.length
})

/** The aircraft of the club that are not in the list yet: type and registration are taken over. */
const equipment = computed(() => all.value.filter(item => item.category === 'AIRCRAFT' && !aircraft.value?.some(own => own.registration.toLowerCase() === item.registration.toLowerCase()))
  .map(({ type, registration }) => ({ label: `${registration} · ${type}`, onSelect: () => edit({ ...emptyForm(), type, registration }) })))

const edit = (item: Form | PrepAircraft | null) => {
  form.value = item ? structuredClone(toRaw(item)) : emptyForm()
  formError.value = null
  open.value = true
}

const save = async () => {
  const { id, ...values } = form.value
  // rows left empty are no entries of the table
  const deviations = values.deviations.filter(row => row.heading !== null && row.deviation !== null)
  saving.value = true
  const { data, error } = await useAPI<PrepAircraft[]>(id ? `/flight-preparation/aircraft/${id}` : '/flight-preparation/aircraft', { method: id ? 'PUT' : 'POST', body: { ...values, deviations } })
  saving.value = false
  if (error.value || !data.value) {
    formError.value = t(error.value?.statusCode === 409 ? 'flightPrep.aircraft.conflict' : error.value?.statusCode === 400 ? 'flightPrep.aircraft.invalid' : 'flightPrep.aircraft.saveError')
    return
  }
  aircraft.value = data.value
  open.value = false
}

const remove = async (item: PrepAircraft) => {
  const { data, error } = await useAPI<PrepAircraft[]>(`/flight-preparation/aircraft/${item.id}`, { method: 'DELETE' })
  errorMessage.value = error.value ? t('flightPrep.aircraft.saveError') : null
  if (data.value) aircraft.value = data.value
}

onMounted(async () => {
  const [own, others] = await Promise.all([
    useAPI<PrepAircraft[]>('/flight-preparation/aircraft', { method: 'GET' }),
    uses(...EQUIPMENT_MODULES) ? useAPI<typeof all.value>('/maintenance/aircraft', { method: 'GET' }) : null
  ])
  if (own.error.value || !own.data.value) errorMessage.value = t('settings.loadError')
  else aircraft.value = own.data.value
  all.value = others?.data.value ?? []
})
</script>
