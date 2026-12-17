<template>
  <section class="rounded-xl border border-default bg-default p-4" data-event-protocol>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.protocol.title') }}</h2>
      <HelpButton topic="events/manage#protocol" />
    </div>

    <template v-if="downloadable">
      <p class="mt-1 text-sm text-muted">{{ $t(ended ? 'events.protocol.finalHint' : 'events.protocol.preliminaryHint') }}</p>
      <div class="mt-4 flex flex-col gap-3 sm:flex-row sm:items-center">
        <USelect v-model="language" :items="languages" :aria-label="$t('events.protocol.language')" class="sm:w-40" data-protocol-language />
        <UButton
          icon="i-lucide-file-down" :label="$t(ended ? 'events.protocol.download' : 'events.protocol.downloadPreliminary')" :loading="loading" :variant="ended ? 'solid' : 'outline'"
          data-protocol-download @click="download"
        />
      </div>
    </template>

    <UAlert
      v-if="ended && !secured" class="mt-4" color="warning" variant="subtle" icon="i-lucide-triangle-alert" :title="$t('events.protocol.missing')" :description="$t('events.protocol.missingHint')"
      data-protocol-missing
    >
      <template #actions>
        <ConfirmationDialog
          variant="outline" color="neutral" icon="" :loading="waiving" :button-label="$t('events.protocol.waive')" button-class="" tooltip=""
          :modal-title="$t('events.protocol.waiveConfirm')" :confirm-label="$t('events.protocol.waive')" :abort-label="$t('common.cancel')" :on-confirm="waive"
        />
      </template>
    </UAlert>
    <p v-else-if="ended" class="mt-4 flex items-start gap-2 text-sm text-default" data-protocol-secured>
      <UIcon name="i-lucide-circle-check" class="mt-0.5 size-4 shrink-0 text-primary" />
      <span>{{ management.protocolSavedAt ? $t('events.protocol.savedAt', { time: formatInstant(management.protocolSavedAt) }) : $t('events.protocol.waivedAt', { time: formatInstant(management.protocolWaivedAt!) }) }}</span>
    </p>

    <p class="flex items-start gap-2 text-sm text-muted" :class="downloadable ? 'mt-3' : 'mt-2'" data-event-deletion>
      <UIcon name="i-lucide-calendar-clock" class="mt-0.5 size-4 shrink-0" />
      <span>{{ deletion }}</span>
    </p>
  </section>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/**
 * The minutes as PDF and when the event is deleted. An ended event stays until its final minutes were downloaded or the club
 * does without them; only a download that arrived is reported to the backend.
 */
const props = defineProps<{ event: EventDetail }>()
const emit = defineEmits<{ saved: [event: EventDetail] }>()

const { t, locale } = useI18n()
const toast = useToast()
const { formatInstant } = useEvents()

const languages = computed(() => ['de', 'en'].map(value => ({ value, label: t(`events.protocol.languages.${value}`) })))
const language = ref(locale.value.startsWith('en') ? 'en' : 'de')
const loading = ref(false)
const waiving = ref(false)

const management = computed(() => props.event.management!)
const ended = computed(() => props.event.status === 'ENDED')
const downloadable = computed(() => ended.value || props.event.status === 'RUNNING')
const secured = computed(() => !!(management.value.protocolSavedAt ?? management.value.protocolWaivedAt))

const deletion = computed(() => {
  if (props.event.status === 'RUNNING') return t('events.protocol.deletion.running')
  const day = management.value.deletionDate
  if (!day) return t('events.protocol.deletion.never')
  const date = formatDay(day, locale.value)
  if (!ended.value) return t('events.protocol.deletion.unused', { date })
  const over = day < localDay()
  if (!secured.value) return t(over ? 'events.protocol.deletion.overdue' : 'events.protocol.deletion.waiting', { date })
  return t(over ? 'events.protocol.deletion.tonight' : 'events.protocol.deletion.after', { date })
})

const fail = (key: string) => toast.add({ title: t(key), icon: 'i-lucide-bomb', color: 'error' })

const download = async () => {
  const { id, status, startsAt } = props.event
  loading.value = true
  const { data, error } = await useAPI<Blob>(`/events/${id}/protocol?lang=${language.value}`, { method: 'GET', responseType: 'blob' })
  if (error.value || !data.value) {
    loading.value = false
    fail('events.protocol.error')
    return
  }
  const url = window.URL.createObjectURL(data.value)
  const link = document.createElement('a')
  link.href = url
  link.download = `${t(status === 'ENDED' ? 'events.protocol.fileName' : 'events.protocol.fileNamePreliminary')}-${startsAt.slice(0, 10)}.pdf`
  link.click()
  window.URL.revokeObjectURL(url)
  if (status === 'ENDED' && !management.value.protocolSavedAt) await note('saved', 'events.protocol.notNoted')
  loading.value = false
}

const note = async (what: 'saved' | 'waive', failure: string) => {
  const { data, error } = await useAPI<EventDetail>(`/events/${props.event.id}/protocol/${what}`, { method: 'POST' })
  if (error.value || !data.value) fail(failure)
  else emit('saved', data.value)
}

const waive = async () => {
  waiving.value = true
  await note('waive', 'events.saveError')
  waiving.value = false
}
</script>
