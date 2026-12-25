<template>
  <div class="space-y-3" data-flight-ops-entry>
    <div class="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-elevated p-3">
      <p class="text-sm text-muted">{{ $t('maintenance.logbook.flightOpsHint') }}</p>
      <div class="flex flex-wrap gap-2">
        <UButton
          color="neutral" variant="outline" icon="i-lucide-file-down" :label="$t('flightOps.protocol')" :loading="downloading"
          data-flight-ops-protocol @click="download"
        />
        <UButton v-if="reachable" :to="`/operations/flight?date=${date}`" icon="i-lucide-plane" :label="$t('maintenance.logbook.openFlightOps')" data-open-flight-ops />
      </div>
    </div>
    <FlightOpsEvents v-if="day" :day="{ ...day, correctable: false }" />
  </div>
</template>

<script lang="ts" setup>
import type { FlightOpsDay } from '~/types/flight-operations'

/** The day of the flight operations of a logbook entry: its events (read only here), the minutes and the way to the day. */
const props = defineProps<{ date: string }>()

const { t } = useI18n()
const toast = useToast()
const { protocolPath } = useFlightOps()
const { isKiosk } = storeToRefs(useUserStore())
const kioskOperation = useKioskOperation()

const day = ref<FlightOpsDay | null>(null)
const downloading = ref(false)
const reachable = computed(() => !isKiosk.value || isKioskPath('/operations/flight', kioskOperation.value))

const load = async () => {
  const { data } = await useAPI<FlightOpsDay>(`/operations/flight/days/${props.date}`, { method: 'GET' })
  day.value = data.value ?? null
}

const download = async () => {
  downloading.value = true
  const { data, error } = await useAPI<Blob>(protocolPath(props.date), { method: 'GET', responseType: 'blob' })
  downloading.value = false
  if (error.value || !(data.value instanceof Blob)) {
    toast.add({ title: t('flightOps.protocolError'), icon: 'i-lucide-bomb', color: 'error' })
    return
  }
  const url = window.URL.createObjectURL(data.value)
  const link = document.createElement('a')
  link.href = url
  link.download = `${t('flightOps.fileName')}-${props.date}.pdf`
  link.click()
  window.URL.revokeObjectURL(url)
}

watch(() => props.date, load, { immediate: true })
</script>
