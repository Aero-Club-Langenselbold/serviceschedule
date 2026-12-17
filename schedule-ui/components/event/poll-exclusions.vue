<template>
  <UModal v-model:open="open" :title="$t('events.polls.exclusions.title')" :description="poll.question">
    <template #actions>
      <HelpButton topic="events/manage#poll-exclusions" dialog />
    </template>
    <template #body>
      <p class="text-sm text-muted">{{ $t('events.polls.exclusions.hint') }}</p>
      <UAlert v-if="failed" class="mt-4" :description="$t('events.saveError')" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" />
      <Spinner v-if="!attendees && !failed" class="mt-4" />
      <p v-else-if="attendees && !attendees.length" class="mt-4 text-sm text-muted">{{ $t('events.attendance.empty') }}</p>
      <div v-else class="mt-4 max-h-80 space-y-3 overflow-y-auto">
        <UCheckbox
          v-for="attendee in attendees" :key="attendee.id" :model-value="excluded.includes(attendee.id)" :label="attendee.name" :data-exclude="attendee.id"
          @update:model-value="excluded = $event ? [...excluded, attendee.id] : excluded.filter(id => id !== attendee.id)"
        />
      </div>
      <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton :label="$t('common.save')" :loading="saving" :disabled="!attendees" data-save-exclusions @click="save" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { Attendance, Attendee } from '~/types/event'
import type { Poll, PollChange } from '~/types/poll'

/** Who has no vote in a draft because the decision concerns them (§ 34 BGB). */
const props = defineProps<{ eventId: string, poll: Poll, change: PollChange }>()
const open = defineModel<boolean>('open', { default: false })

const attendees = ref<Attendee[] | null>(null)
const excluded = ref<string[]>([])
const failed = ref(false)
const saving = ref(false)

watch(open, async (isOpen) => {
  if (!isOpen) return
  attendees.value = null
  failed.value = false
  excluded.value = [...props.poll.management!.exclusions]
  const { data, error } = await useAPI<Attendance>(`/events/${props.eventId}/attendees`, { method: 'GET' })
  failed.value = !!error.value
  attendees.value = data.value?.attendees ?? null
}, { immediate: true })

const save = async () => {
  saving.value = true
  failed.value = await props.change(`/${props.poll.id}/exclusions`, 'PUT', { attendeeIds: excluded.value }) !== null
  saving.value = false
  if (!failed.value) open.value = false
}
</script>
