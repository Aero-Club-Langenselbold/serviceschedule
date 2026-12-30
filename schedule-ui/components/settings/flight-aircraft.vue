<template>
  <section class="space-y-4 rounded-xl border border-default bg-default p-4" data-flight-aircraft>
    <Messages v-if="errorMessage" :error-message="errorMessage" :success-message="null" />
    <p v-if="aircraft && !aircraft.length" class="text-muted" data-no-aircraft>{{ $t('flightPrep.aircraft.none') }}</p>
    <ul v-else-if="aircraft" class="divide-y divide-default">
      <li v-for="item in aircraft" :key="item.id ?? item.aircraftId!" class="flex items-center gap-2 py-2" :data-aircraft="item.id ?? item.aircraftId">
        <div class="min-w-0 flex-1">
          <p class="flex flex-wrap items-center gap-2 font-medium text-highlighted wrap-anywhere">{{ item.registration }} · {{ item.type }} <UBadge v-if="item.aircraftId" color="neutral" variant="subtle" :label="$t('flightPrep.aircraft.ofClub')" data-of-club /></p>
          <p class="text-sm text-muted">{{ summary(item) }}</p>
        </div>
        <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="$t('common.edit')" data-edit-flight-aircraft @click="edit(item)" />
        <ConfirmationDialog
          v-if="item.id"
          variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class="" :tooltip="$t('common.delete')" :confirm-label="$t('common.delete')" :abort-label="$t('common.cancel')"
          :modal-title="$t(item.aircraftId ? 'flightPrep.aircraft.deleteValuesConfirm' : 'flightPrep.aircraft.deleteConfirm', { name: item.registration })" :on-confirm="() => remove(item)"
        />
      </li>
    </ul>
    <UButton icon="i-lucide-plus" :label="$t('flightPrep.aircraft.add')" :disabled="!aircraft" data-add-flight-aircraft @click="edit(null)" />

    <UModal v-model:open="open" :title="$t(isNew ? 'flightPrep.aircraft.add' : 'flightPrep.aircraft.edit')" :description="$t('flightPrep.aircraft.formHint')" :ui="{ content: 'sm:max-w-2xl' }">
      <template #actions><HelpButton topic="operations/flight-preparation-settings#aircraft" dialog /></template>
      <template #body>
        <form id="flight-aircraft" class="space-y-4" novalidate data-flight-aircraft-form @submit.prevent="save">
          <Messages v-if="formError" :error-message="formError" :success-message="null" />
          <p v-if="form.aircraftId" class="font-medium text-highlighted" data-club-name>{{ form.registration }} · {{ form.type }}</p>
          <div v-else class="grid grid-cols-2 gap-3">
            <UFormField :label="$t('flightPrep.aircraft.type')" required><UInput v-model="form.type" maxlength="100" class="w-full" data-form-type /></UFormField>
            <UFormField :label="$t('flightPrep.aircraft.registration')" required><UInput v-model="form.registration" maxlength="20" class="w-full" data-form-registration /></UFormField>
          </div>
          <FlightPrepAircraftValues v-model="values" />
        </form>
      </template>
      <template #footer>
        <UButton type="submit" form="flight-aircraft" :label="$t('common.save')" :loading="saving" :disabled="saving || !areAircraftValuesComplete(values) || !form.type.trim() || !form.registration.trim()" data-save-flight-aircraft />
        <UButton color="neutral" variant="ghost" :label="$t('common.cancel')" @click="open = false" />
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import type { PrepAircraft } from '~/types/flight-preparation'

/** The aircraft the members choose in the course calculation: the ones of the club, which only get their values here, and further ones. */
const { t } = useI18n()

const aircraft = ref<PrepAircraft[] | null>(null)
const errorMessage = ref<string | null>(null)
const formError = ref<string | null>(null)
const open = ref(false)
const saving = ref(false)

const emptyForm = () => ({ id: null as string | null, aircraftId: null as string | null, version: null as number | null, type: '', registration: '' })
const form = ref(emptyForm())
const values = ref<AircraftValues>(emptyAircraftValues())
const isNew = computed(() => !form.value.id && !form.value.aircraftId)

const summary = (item: PrepAircraft) => item.id === null ? t('flightPrep.aircraft.noValues') : [
  item.glideRatio !== null && `${t('flightPrep.aircraft.glideRatio')} ${item.glideRatio.toLocaleString(t('app.dateLocale'))}`,
  t(item.deviations.length ? 'flightPrep.aircraft.withDeviations' : 'flightPrep.aircraft.withoutDeviations'),
  item.ballast && t('flightPrep.aircraft.withBallast', { litres: item.ballast.litres })
].filter(Boolean).join(' · ')

const edit = (item: PrepAircraft | null) => {
  form.value = item ? { id: item.id, aircraftId: item.aircraftId, version: item.version, type: item.type, registration: item.registration } : emptyForm()
  values.value = item ? aircraftValuesOf(item) : emptyAircraftValues()
  formError.value = null
  open.value = true
}

const save = async () => {
  const { id, aircraftId, version, type, registration } = form.value
  const body = { ...aircraftValuesBody(values.value), version }
  saving.value = true
  const { data, error } = aircraftId
    ? await useAPI<PrepAircraft[]>(`/flight-preparation/club-aircraft/${aircraftId}`, { method: 'PUT', body })
    : await useAPI<PrepAircraft[]>(id ? `/flight-preparation/aircraft/${id}` : '/flight-preparation/aircraft', { method: id ? 'PUT' : 'POST', body: { ...body, type, registration } })
  saving.value = false
  if (error.value || !data.value) {
    formError.value = t(aircraftErrorKey(error.value?.statusCode))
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
  const { data, error } = await useAPI<PrepAircraft[]>('/flight-preparation/aircraft', { method: 'GET' })
  if (error.value || !data.value) errorMessage.value = t('settings.loadError')
  else aircraft.value = data.value
})
</script>
