<template>
  <UModal v-model:open="open" :title="$t(!event ? 'events.form.add' : isActivity(event) ? 'events.activity.edit' : 'events.form.edit')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton :topic="activity ? 'events/activities#create' : 'events/manage#create'" dialog />
    </template>
    <template #body>
      <form id="event-form" class="space-y-5" novalidate @submit.prevent="save">
        <UAlert v-if="errorMessage" :description="errorMessage" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" data-event-form-error />
        <!-- first of all: it decides about everything below and never changes -->
        <UFormField v-if="!event" :label="$t('events.form.kind')" :help="$t('events.form.kindHint')" required>
          <URadioGroup v-model="form.kind" :items="kinds" variant="card" data-event-kind />
        </UFormField>
        <template v-if="form.kind">
          <UAlert v-if="!event" :description="$t(activity ? 'events.activity.addHint' : 'events.form.addHint')" icon="i-lucide-info" color="info" variant="subtle" data-event-add-hint />
          <UFormField :label="$t('events.form.name')" required>
            <UInput v-model="form.name" maxlength="150" class="w-full" :placeholder="$t(activity ? 'events.activity.namePlaceholder' : 'events.form.namePlaceholder')" autofocus data-event-name />
          </UFormField>
          <UFormField v-if="activity && typeItems.length > 1" :label="$t('events.activity.type')">
            <USelect v-model="form.typeId" :items="typeItems" class="w-full" data-event-type />
          </UFormField>
          <div class="grid gap-4 sm:grid-cols-2">
            <UFormField :label="$t('events.form.startsAt')" required>
              <UInput v-model="form.startsAt" type="datetime-local" class="w-full" data-event-starts />
            </UFormField>
            <UFormField :label="$t('events.form.endsAt')" :error="periodInvalid ? $t('events.form.periodInvalid') : undefined">
              <UInput v-model="form.endsAt" type="datetime-local" class="w-full" :min="form.startsAt || undefined" data-event-ends />
            </UFormField>
          </div>
          <UFormField :label="$t('events.form.location')">
            <UInput v-model="form.location" maxlength="200" class="w-full" data-event-location />
          </UFormField>
          <UFormField :label="$t('events.form.description')" :help="$t(activity ? 'events.activity.descriptionHint' : 'events.form.descriptionHint')">
            <UTextarea v-model="form.description" :rows="4" :maxlength="5000" autoresize class="w-full" data-event-description />
          </UFormField>
          <template v-if="activity">
            <USwitch v-model="form.selfRegistration" :label="$t('events.activity.selfRegistration')" :description="$t('events.activity.selfRegistrationHint')" data-self-registration />
            <div class="grid gap-4 sm:grid-cols-2">
              <UFormField :label="$t('events.activity.registrationUntil')" :help="$t('events.activity.registrationUntilHint')" :error="untilInvalid ? $t('events.activity.untilInvalid') : undefined">
                <UInput v-model="form.registrationUntil" type="date" class="w-full" :max="form.startsAt.slice(0, 10) || undefined" data-registration-until />
              </UFormField>
              <UFormField :label="$t('events.activity.maxParticipants')" :help="$t('events.activity.maxParticipantsHint')" :error="maximumInvalid ? $t('events.form.quorumInvalid', { max: 100000 }) : undefined">
                <UInput v-model="form.maxParticipants" type="number" min="1" max="100000" class="w-full" data-max-participants />
              </UFormField>
            </div>
          </template>
          <template v-else>
            <UFormField :label="$t('events.form.joinMode')">
              <URadioGroup v-model="form.joinMode" :items="joinModes" data-event-join-mode />
            </UFormField>
            <!-- § 32 (2) BGB: taking part from elsewhere needs the invitation or the bylaws -->
            <UAlert
              v-if="form.joinMode === 'LIST'" :description="$t('events.form.listHint')" icon="i-lucide-scale" color="warning" variant="subtle" data-event-list-hint
            />
            <div class="grid gap-4 sm:grid-cols-2">
              <UFormField :label="$t('events.form.quorum')" :help="$t('events.form.quorumHint')">
                <USelect v-model="form.quorumType" :items="quorumTypes" class="w-full" data-event-quorum-type />
              </UFormField>
              <UFormField
                v-if="form.quorumType !== NO_QUORUM" :label="$t(form.quorumType === 'PERCENT' ? 'events.form.quorumPercent' : 'events.form.quorumCount')"
                required :error="quorumInvalid && form.quorumValue !== '' ? $t('events.form.quorumInvalid', { max: quorumMax }) : undefined"
              >
                <UInput v-model="form.quorumValue" type="number" min="1" :max="quorumMax" class="w-full" data-event-quorum-value />
              </UFormField>
            </div>
          </template>
        </template>
      </form>
    </template>
    <template #footer>
      <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="open = false" />
        <UButton type="submit" form="event-form" :label="$t('common.save')" :loading="saving" :disabled="!valid" data-save-event />
      </div>
    </template>
  </UModal>
</template>

<script lang="ts" setup>
import type { EventDetail, EventInput, EventKind, EventTypeRef, JoinMode, QuorumType } from '~/types/event'
import { NO_SELECTION } from '~/composables/useMaintenance'

/**
 * Creates a meeting (members see it at once and hear of it) or an activity, or changes its details; what belongs to the minutes
 * stays as it is.
 */
const props = defineProps<{ event?: EventDetail | null }>()
const emit = defineEmits<{ saved: [event: EventDetail] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()

const NO_QUORUM = 'NONE'
const empty = () => ({
  kind: undefined as EventKind | undefined, typeId: NO_SELECTION, selfRegistration: true, registrationUntil: '', maxParticipants: '' as string | number,
  name: '', startsAt: '', endsAt: '', location: '', description: '', joinMode: 'CODE' as JoinMode, quorumType: NO_QUORUM as QuorumType | typeof NO_QUORUM, quorumValue: '' as string | number
})
const form = ref(empty())
const saving = ref(false)
const errorMessage = ref<string | null>(null)

const activity = computed(() => form.value.kind === 'ACTIVITY')
const kinds = computed(() => (['MEETING', 'ACTIVITY'] as const).map(value => ({ value, label: t(`events.kind.${value}`), description: t(`events.form.kinds.${value}`) })))
const types = ref<EventTypeRef[]>([])
const typeItems = computed(() => [{ value: NO_SELECTION, label: t('events.activity.noType') }, ...types.value.map(type => ({ value: type.id, label: type.name }))])
const loadTypes = async () => {
  const { data } = await useAPI<EventTypeRef[]>('/events/types', { method: 'GET' })
  types.value = data.value ?? types.value
}
watch(() => open.value && activity.value, (needed) => { if (needed) loadTypes() })

const joinModes = computed(() => (['CODE', 'LIST'] as const).map(value => ({ value, label: t(`events.joinMode.${value}`), description: t(`events.form.joinModeHint.${value}`) })))
const quorumTypes = computed(() => [NO_QUORUM, 'COUNT', 'PERCENT'].map(value => ({ value, label: t(`events.form.quorumTypes.${value}`) })))

// the event as it was when the form opened: the page follows it live, changes of somebody else have to be a conflict
let base: EventDetail | null = null
watch(open, (isOpen) => {
  if (!isOpen) return
  errorMessage.value = null
  const event = base = props.event ?? null
  const details = event?.activity
  form.value = event && details
    ? {
        ...empty(),
        kind: 'ACTIVITY',
        name: event.name,
        startsAt: event.startsAt.slice(0, 16),
        endsAt: event.endsAt?.slice(0, 16) ?? '',
        location: event.location ?? '',
        description: details.description ?? '',
        typeId: details.type?.id ?? NO_SELECTION,
        selfRegistration: details.selfRegistration,
        registrationUntil: details.registrationUntil ?? '',
        maxParticipants: details.maxParticipants ?? ''
      }
    : event?.management
    ? {
        ...empty(),
        kind: 'MEETING',
        name: event.name,
        // the fields want minutes, not seconds
        startsAt: event.startsAt.slice(0, 16),
        endsAt: event.endsAt?.slice(0, 16) ?? '',
        location: event.location ?? '',
        description: event.management.description ?? '',
        joinMode: event.management.joinMode,
        quorumType: event.management.quorumType ?? NO_QUORUM,
        quorumValue: event.management.quorumValue ?? ''
      }
    : empty()
}, { immediate: true })

// local times in the same format compare as strings
const periodInvalid = computed(() => !!form.value.startsAt && !!form.value.endsAt && form.value.endsAt <= form.value.startsAt)
const quorumMax = computed(() => form.value.quorumType === 'PERCENT' ? 100 : 100000)
const quorumInvalid = computed(() => {
  if (activity.value || form.value.quorumType === NO_QUORUM) return false
  const value = Number(form.value.quorumValue)
  return form.value.quorumValue === '' || !Number.isInteger(value) || value < 1 || value > quorumMax.value
})
const untilInvalid = computed(() => activity.value && !!form.value.registrationUntil && !!form.value.startsAt && form.value.registrationUntil > form.value.startsAt.slice(0, 10))
const maximumInvalid = computed(() => {
  if (!activity.value || form.value.maxParticipants === '') return false
  const value = Number(form.value.maxParticipants)
  return !Number.isInteger(value) || value < 1 || value > 100000
})
const valid = computed(() => !!form.value.kind && !untilInvalid.value && !maximumInvalid.value && !!form.value.name.trim() && !!form.value.startsAt && !periodInvalid.value && !quorumInvalid.value)

const save = async () => {
  if (!valid.value || saving.value) return
  errorMessage.value = null
  const { name, startsAt, endsAt, location, description, joinMode, quorumType, quorumValue, typeId, selfRegistration, registrationUntil, maxParticipants } = form.value
  const kind = form.value.kind!
  const body: EventInput = {
    ...(base ? eventInput(base) : { version: null, ...NO_MEETING, ...NO_ACTIVITY }),
    kind, name, startsAt, location, description,
    endsAt: endsAt || null,
    ...(activity.value
      ? { typeId: typeId === NO_SELECTION ? null : typeId, selfRegistration, registrationUntil: registrationUntil || null, maxParticipants: maxParticipants === '' ? null : Number(maxParticipants) }
      : { joinMode, quorumType: quorumType === NO_QUORUM ? null : quorumType, quorumValue: quorumType === NO_QUORUM ? null : Number(quorumValue) })
  }
  saving.value = true
  const { data, error } = base
    ? await useAPI<EventDetail>(`/events/${base.id}`, { method: 'PUT', body })
    : await useAPI<EventDetail>('/events', { method: 'POST', body })
  saving.value = false
  if (error.value || !data.value) {
    // stays open with everything that was typed in
    errorMessage.value = t(error.value?.statusCode === 409 ? 'events.conflict' : 'events.saveError')
    return
  }
  open.value = false
  emit('saved', data.value)
}
</script>
