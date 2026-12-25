<template>
  <UModal v-model:open="open" :title="$t('flightOps.release.title')" :ui="{ content: 'sm:max-w-lg' }">
    <template #actions>
      <HelpButton topic="operations/flight-operations#releases" dialog />
    </template>
    <template #body>
      <form id="flight-release-form" class="space-y-4" @submit.prevent="save">
        <UFormField :label="$t('flightOps.release.sector')" required>
          <USelect v-model="sectorId" :items="sectorItems" class="w-full" data-release-sector />
        </UFormField>
        <UFormField :label="$t('flightOps.release.lower')">
          <div class="flex flex-wrap items-center gap-3">
            <USwitch v-model="ground" :label="$t('flightOps.altitude.ground')" data-release-ground />
            <FlightOpsAltitudeInput v-model="lower" :label="$t('flightOps.release.lower')" :ground="ground" data-release-lower />
          </div>
        </UFormField>
        <UFormField :label="$t('flightOps.release.upper')" required>
          <FlightOpsAltitudeInput v-model="upper" :label="$t('flightOps.release.upper')" data-release-upper />
        </UFormField>
        <UFormField :label="$t('flightOps.release.contact')" :help="$t('flightOps.release.contactHint')" required>
          <UInput v-model="contact" maxlength="200" class="w-full" data-release-contact />
        </UFormField>
        <UFormField :label="$t('flightOps.time')" :help="$t('flightOps.timeHint')">
          <UInput v-model="time" type="time" class="w-36" data-release-time />
        </UFormField>
        <p v-if="invalid" class="text-sm text-error" data-release-invalid>{{ invalid }}</p>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="flight-release-form" icon="i-lucide-check" :label="$t('flightOps.release.save')" :loading="saving" :disabled="!!invalid" data-release-save />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Altitude, FlightOpsDay } from '~/types/flight-operations'
import { ALTITUDE_MAX } from '~/composables/useFlightOps'

/**
 * Enters the release of a sector: only the sectors of the settings that are not released already, the limits (lower
 * GND or an altitude), who granted it and when (now without time).
 */
const props = defineProps<{ day: FlightOpsDay }>()
const emit = defineEmits<{ saved: [day: FlightOpsDay] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { momentOf } = useFlightOps()

const sectorId = ref<string | undefined>()
const ground = ref(true)
const lower = ref<Altitude | null>(null)
const upper = ref<Altitude | null>(null)
const contact = ref('')
const time = ref('')
const saving = ref(false)

const sectorItems = computed(() => props.day.sectors
  .filter(sector => !props.day.openReleases.some(release => release.sectorId === sector.id))
  .map(sector => ({ label: sector.name, value: sector.id })))

watch(open, (isOpen) => {
  if (isOpen) {
    sectorId.value = sectorItems.value[0]?.value
    ground.value = true
    lower.value = null
    upper.value = null
    contact.value = ''
    time.value = ''
  }
}, { immediate: true })

const feet = (altitude: Altitude) => altitude.unit === 'FL' ? altitude.value * 100 : altitude.value

/** The rules of the backend: a sector, an upper limit within its unit, the lower one below it, who granted it. */
const invalid = computed(() => {
  if (!sectorId.value || !upper.value || !contact.value.trim()) {
    return null
  }
  const limits = [upper.value, ...(ground.value || !lower.value ? [] : [lower.value])]
  if (limits.some(limit => limit.value < 0 || limit.value > ALTITUDE_MAX[limit.unit])) {
    return t('flightOps.release.tooHigh')
  }
  if (!ground.value && lower.value && feet(lower.value) >= feet(upper.value)) {
    return t('flightOps.release.upsideDown')
  }
  return null
})

const save = async () => {
  if (!sectorId.value || !upper.value || !contact.value.trim() || invalid.value) {
    toast.add({ title: t('flightOps.release.incomplete'), icon: 'i-lucide-triangle-alert', color: 'warning' })
    return
  }
  saving.value = true
  const { data, error } = await useAPI<FlightOpsDay>('/operations/flight/today/releases', {
    method: 'POST',
    body: { sectorId: sectorId.value, lower: ground.value ? null : lower.value, upper: upper.value, contact: contact.value.trim(), occurredAt: momentOf(props.day.date, time.value) }
  })
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t(error.value?.statusCode === 409 ? 'flightOps.conflict' : 'flightOps.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  open.value = false
  emit('saved', data.value)
}
</script>
