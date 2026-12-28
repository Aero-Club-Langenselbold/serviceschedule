<template>
  <div class="space-y-6" data-activity-manager>
    <section class="rounded-xl border border-default bg-default p-4" data-activity-state>
      <div class="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div class="space-y-1 text-sm text-muted">
          <p class="flex items-center gap-2">
            <UBadge v-if="activity.cancelledAt" color="error" variant="subtle" data-event-cancelled>{{ $t('events.activity.cancelled') }}</UBadge>
            <UBadge v-else :color="statusColor(event.status)" variant="subtle" data-event-status>{{ statusLabel(event.status) }}</UBadge>
            <span>{{ activity.cancelledAt ? $t('events.activity.cancelledAt', { time: formatInstant(activity.cancelledAt) }) : $t('events.activity.statusHint') }}</span>
          </p>
          <p data-deletion>{{ deletion }}</p>
        </div>
        <UButton v-if="cancellable" color="error" variant="outline" icon="i-lucide-calendar-x" class="shrink-0" :label="$t('events.activity.cancel')" data-cancel-activity @click="cancelOpen = true" />
      </div>
    </section>

    <section class="rounded-xl border border-default bg-default p-4" data-manage-organizers>
      <div class="flex items-center gap-1">
        <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.activity.organizers') }}</h2>
        <HelpButton topic="events/activity-manage#organizers" />
        <UButton v-if="canManageEvents" class="ms-auto" size="sm" color="neutral" variant="outline" icon="i-lucide-pencil" :label="$t('common.edit')" data-edit-organizers @click="openOrganizers" />
      </div>
      <p class="mt-1 text-sm text-muted">{{ $t('events.activity.organizersHint') }}</p>
      <p v-if="!activity.organizers.length" class="mt-3 text-sm text-default" data-no-organizers>{{ $t('events.activity.noOrganizers') }}</p>
      <ul v-else class="mt-3 flex flex-wrap gap-2">
        <li v-for="person in activity.organizers" :key="person.id">
          <UBadge color="neutral" variant="soft" size="lg" icon="i-lucide-user" :data-organizer="person.id">{{ person.name ?? $t('common.unknownUser') }}</UBadge>
        </li>
      </ul>
    </section>

    <EventRegistrations :event="event" manage @reload="emit('reload')" />
    <EventActivityDetails :event="event" />

    <UModal v-model:open="organizersOpen" :title="$t('events.activity.organizersEdit')" :description="$t('events.activity.organizersEditHint')">
      <template #body>
        <USelectMenu
          v-model="organizerIds" :items="candidateItems" value-key="value" multiple class="w-full" icon="i-lucide-user" :loading="!candidates" :placeholder="$t('events.activity.chooseOrganizers')"
          :search-input="{ placeholder: $t('events.attendance.search') }" :aria-label="$t('events.activity.organizers')" data-organizer-select
        />
      </template>
      <template #footer>
        <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="organizersOpen = false" />
          <UButton :label="$t('common.save')" :loading="saving" :disabled="!candidates" data-save-organizers @click="saveOrganizers" />
        </div>
      </template>
    </UModal>

    <UModal v-model:open="cancelOpen" :title="$t('events.activity.cancelTitle')" :description="event.name">
      <template #body>
        <p class="text-sm text-default">{{ $t('events.activity.cancelText') }}</p>
        <div class="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('events.activity.keep')" @click="cancelOpen = false" />
          <UButton color="error" icon="i-lucide-calendar-x" :label="$t('events.activity.cancel')" :loading="saving" data-confirm-cancel @click="cancel" />
        </div>
      </template>
    </UModal>
  </div>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'
import type { Person } from '~/types/maintenance'

/** The management of an activity, for its organizers and event administrators (who alone name the organizers). */
const props = defineProps<{ event: EventDetail }>()
const emit = defineEmits<{ changed: [event: EventDetail], reload: [] }>()

const { t, locale } = useI18n()
const toast = useToast()
const { canManageEvents } = storeToRefs(useUserStore())
const { statusLabel, statusColor, formatInstant } = useEvents()

const activity = computed(() => props.event.activity!)
const cancellable = computed(() => !activity.value.cancelledAt && props.event.status !== 'ENDED')
const deletion = computed(() => {
  const date = activity.value.management!.deletionDate
  return date ? t('events.activity.deletion', { date: formatDay(date, locale.value) }) : t('events.activity.deletionNever')
})
const saving = ref(false)
const cancelOpen = ref(false)
const organizersOpen = ref(false)
const organizerIds = ref<string[]>([])
const candidates = ref<Person[] | null>(null)
const candidateItems = computed(() => (candidates.value ?? []).map(person => ({ value: person.id, label: person.name ?? t('common.unknownUser') })))

const send = async (path: string, options: { method: 'POST' | 'PUT', body?: object }, done: string) => {
  saving.value = true
  const { data, error } = await useAPI<EventDetail>(`/events/${props.event.id}/${path}`, options)
  saving.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    emit('reload')
    return false
  }
  emit('changed', data.value)
  toast.add({ title: t(done), icon: 'i-lucide-circle-check', color: 'primary' })
  return true
}

const openOrganizers = async () => {
  organizerIds.value = activity.value.organizers.map(person => person.id)
  organizersOpen.value = true
  const { data, error } = await useAPI<Person[]>(`/events/${props.event.id}/organizer-candidates`, { method: 'GET' })
  if (error.value) toast.add({ title: t('events.loadError'), icon: 'i-lucide-bomb', color: 'error' })
  candidates.value = data.value ?? candidates.value
}
const saveOrganizers = async () => {
  if (await send('organizers', { method: 'PUT', body: { userIds: organizerIds.value } }, 'events.saved')) organizersOpen.value = false
}
const cancel = async () => {
  await send('cancel', { method: 'POST' }, 'events.activity.cancelDone')
  cancelOpen.value = false
}
</script>
