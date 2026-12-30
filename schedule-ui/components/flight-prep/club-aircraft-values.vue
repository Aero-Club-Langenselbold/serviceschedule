<template>
  <section v-if="aircraft || failed" class="space-y-3" data-club-aircraft-values>
    <div class="flex items-center gap-1">
      <h3 class="font-medium text-highlighted">{{ $t('flightPrep.aircraft.values') }}</h3>
      <HelpButton topic="operations/flight-preparation-settings#aircraft" dialog />
    </div>
    <p class="text-sm text-muted">{{ $t('flightPrep.aircraft.valuesHint') }}</p>
    <Messages v-if="failed" :error-message="failed" :success-message="null" />
    <form v-if="aircraft" class="space-y-4" novalidate @submit.prevent="save">
      <FlightPrepAircraftValues v-model="values" narrow />
      <div class="flex justify-end">
        <UButton type="submit" size="sm" icon="i-lucide-check" :label="$t('flightPrep.aircraft.saveValues')" :loading="saving" :disabled="!changed || !areAircraftValuesComplete(values)" data-save-aircraft-values />
      </div>
    </form>
  </section>
</template>

<script lang="ts" setup>
import type { PrepAircraft } from '~/types/flight-preparation'

/** What the course calculation needs of an aircraft of the club, stored apart from the form around it. */
const props = defineProps<{ aircraftId: string }>()

const { t } = useI18n()
const toast = useToast()
const aircraft = ref<PrepAircraft | null>(null)
const values = ref<AircraftValues>(emptyAircraftValues())
const saved = ref('')
const saving = ref(false)
const failed = ref<string | null>(null)
const changed = computed(() => JSON.stringify(values.value) !== saved.value)

const show = (list: PrepAircraft[]) => {
  aircraft.value = list.find(item => item.aircraftId === props.aircraftId) ?? null
  if (aircraft.value) values.value = aircraftValuesOf(aircraft.value)
  saved.value = JSON.stringify(values.value)
}
const save = async () => {
  saving.value = true
  const { data, error } = await useAPI<PrepAircraft[]>(`/flight-preparation/club-aircraft/${props.aircraftId}`, { method: 'PUT', body: { ...aircraftValuesBody(values.value), version: aircraft.value!.version } })
  saving.value = false
  failed.value = error.value || !data.value ? t(aircraftErrorKey(error.value?.statusCode)) : null
  if (!data.value || failed.value) return
  show(data.value)
  toast.add({ title: t('flightPrep.aircraft.valuesSaved'), icon: 'i-lucide-check', color: 'success' })
}
onMounted(async () => {
  const { data, error } = await useAPI<PrepAircraft[]>('/flight-preparation/aircraft', { method: 'GET' })
  if (error.value || !data.value) failed.value = t('settings.loadError')
  else show(data.value)
})
</script>
