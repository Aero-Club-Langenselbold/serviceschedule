<template>
  <UModal v-model:open="open" :title="$t('events.activity.inviteTitle')" :description="event.name">
    <template #actions>
      <HelpButton topic="events/activity-manage#invite" dialog />
    </template>
    <template #body>
      <div class="space-y-5">
        <UAlert v-if="errorMessage" color="error" variant="subtle" icon="i-lucide-circle-alert" :description="errorMessage" role="alert" data-invite-error />
        <URadioGroup v-model="mode" :items="modes" data-invite-mode />
        <div v-if="mode === 'MEMBERS'" class="space-y-3">
          <ul v-if="chosen.length" class="flex flex-wrap gap-2" data-chosen-members>
            <li v-for="member in chosen" :key="member.id">
              <UButton size="sm" color="neutral" variant="soft" trailing-icon="i-lucide-x" :label="member.name" :aria-label="$t('events.activity.unchoose', { name: member.name })" @click="toggle(member)" />
            </li>
          </ul>
          <EventMemberSearch ref="search" :event-id="event.id" activity entering @choose="choose" />
        </div>
        <div v-else-if="mode === 'STATUSES'" class="space-y-2">
          <UCheckbox
            v-for="status in event.activity!.management!.memberStatuses" :key="status" :model-value="statuses.includes(status)" :label="status" :data-invite-status="status"
            @update:model-value="statuses = $event ? [...statuses, status] : statuses.filter(name => name !== status)"
          />
        </div>
        <p class="text-sm text-muted">{{ $t('events.activity.inviteHint') }}</p>
      </div>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton icon="i-lucide-mail-plus" :label="$t('events.activity.invite')" :loading="saving" :disabled="!ready" data-confirm-invite @click="save" />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { EventCandidate, EventDetail } from '~/types/event'

/** Invites members to an activity: chosen ones, everybody of some statuses or everybody. Who is on the list already is left out. */
const props = defineProps<{ event: EventDetail }>()
const emit = defineEmits<{ invited: [] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()
const toast = useToast()

const MODES = ['MEMBERS', 'STATUSES', 'EVERYBODY'] as const
const mode = ref<typeof MODES[number]>('MEMBERS')
const modes = computed(() => MODES.filter(value => value !== 'STATUSES' || props.event.activity!.management!.memberStatuses.length)
  .map(value => ({ value, label: t(`events.activity.inviteModes.${value}`) })))
const chosen = ref<EventCandidate[]>([])
const statuses = ref<string[]>([])
const saving = ref(false)
const errorMessage = ref<string | null>(null)
const search = ref<{ clear: () => void } | null>(null)
const ready = computed(() => mode.value === 'EVERYBODY' || (mode.value === 'MEMBERS' ? !!chosen.value.length : !!statuses.value.length))

watch(open, (isOpen) => {
  if (!isOpen) return
  mode.value = 'MEMBERS'
  chosen.value = []
  statuses.value = []
  errorMessage.value = null
})

const toggle = (member: EventCandidate) => {
  chosen.value = chosen.value.some(other => other.id === member.id) ? chosen.value.filter(other => other.id !== member.id) : [...chosen.value, member]
}
const choose = (member: EventCandidate) => {
  if (!chosen.value.some(other => other.id === member.id)) toggle(member)
  search.value?.clear()
}

const save = async () => {
  saving.value = true
  errorMessage.value = null
  const body = mode.value === 'EVERYBODY' ? { everybody: true } : mode.value === 'MEMBERS' ? { participantIds: chosen.value.map(member => member.id) } : { memberStatuses: statuses.value }
  const { data, error } = await useAPI<{ invited: number, unreachable: number }>(`/events/${props.event.id}/invitations`, { method: 'POST', body })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('events.saveError')
    return
  }
  const { invited, unreachable } = data.value
  // the application sends no e-mails: organizers have to know whom to tell in another way
  toast.add({
    title: t('events.activity.invited', invited), description: unreachable ? t('events.activity.unreachable', unreachable) : undefined,
    icon: 'i-lucide-circle-check', color: 'primary'
  })
  open.value = false
  emit('invited')
}
</script>
