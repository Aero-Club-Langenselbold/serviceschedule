<template>
  <UModal v-model:open="open" :title="release ? $t('flightOps.withdraw.title', { sector: release.sector }) : ''" :ui="{ content: 'sm:max-w-lg' }">
    <template #actions>
      <HelpButton topic="operations/flight-operations#releases" dialog />
    </template>
    <template #body>
      <form id="flight-withdraw-form" class="space-y-4" @submit.prevent="save">
        <UFormField :label="$t('flightOps.withdraw.contact')" :help="$t('flightOps.release.contactHint')" required>
          <UInput v-model="contact" maxlength="200" class="w-full" data-withdraw-contact />
        </UFormField>
        <UFormField :label="$t('flightOps.time')" :help="$t('flightOps.timeHint')">
          <UInput v-model="time" type="time" class="w-36" data-withdraw-time />
        </UFormField>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton
          type="submit" form="flight-withdraw-form" color="warning" icon="i-lucide-undo-2" :label="$t('flightOps.withdraw.save')" :loading="saving"
          :disabled="!contact.trim()" data-withdraw-save
        />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { FlightOpsDay, OpenRelease } from '~/types/flight-operations'

/** Enters that a release was withdrawn, by whom and when (now without time). */
const props = defineProps<{ day: FlightOpsDay, release: OpenRelease | null }>()
const emit = defineEmits<{ saved: [day: FlightOpsDay] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()
const { momentOf } = useFlightOps()

const contact = ref('')
const time = ref('')
const saving = ref(false)

watch(open, (isOpen) => {
  if (isOpen) {
    contact.value = props.release?.contact ?? ''
    time.value = ''
  }
}, { immediate: true })

const save = async () => {
  if (!props.release || !contact.value.trim()) {
    return
  }
  saving.value = true
  const { data, error } = await useAPI<FlightOpsDay>(`/operations/flight/today/releases/${props.release.grantId}/withdraw`, {
    method: 'POST', body: { contact: contact.value.trim(), occurredAt: momentOf(props.day.date, time.value) }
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
