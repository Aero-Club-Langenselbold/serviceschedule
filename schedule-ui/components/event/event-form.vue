<template>
  <UModal v-model:open="open" :title="$t(event ? 'events.form.edit' : 'events.form.add')" :ui="{ content: 'sm:max-w-2xl' }">
    <template #actions>
      <HelpButton topic="events/manage#create" dialog />
    </template>
    <template #body>
      <form id="event-form" class="space-y-5" novalidate @submit.prevent="save">
        <UAlert v-if="errorMessage" :description="errorMessage" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" data-event-form-error />
        <UAlert v-if="!event" :description="$t('events.form.addHint')" icon="i-lucide-info" color="info" variant="subtle" data-event-add-hint />
        <UFormField :label="$t('events.form.name')" required>
          <UInput v-model="form.name" maxlength="150" class="w-full" :placeholder="$t('events.form.namePlaceholder')" autofocus data-event-name />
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
        <UFormField :label="$t('events.form.description')" :help="$t('events.form.descriptionHint')">
          <UTextarea v-model="form.description" :rows="4" :maxlength="5000" autoresize class="w-full" data-event-description />
        </UFormField>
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
import type { EventDetail, EventInput, JoinMode, QuorumType } from '~/types/event'

/** Creates an event (members see it at once and hear of it) or changes its details; what belongs to the minutes stays as it is. */
const props = defineProps<{ event?: EventDetail | null }>()
const emit = defineEmits<{ saved: [event: EventDetail] }>()
const open = defineModel<boolean>('open', { default: false })

const { t } = useI18n()

const NO_QUORUM = 'NONE'
const empty = () => ({
  name: '', startsAt: '', endsAt: '', location: '', description: '', joinMode: 'CODE' as JoinMode, quorumType: NO_QUORUM as QuorumType | typeof NO_QUORUM, quorumValue: '' as string | number
})
const form = ref(empty())
const saving = ref(false)
const errorMessage = ref<string | null>(null)

const joinModes = computed(() => (['CODE', 'LIST'] as const).map(value => ({ value, label: t(`events.joinMode.${value}`), description: t(`events.form.joinModeHint.${value}`) })))
const quorumTypes = computed(() => [NO_QUORUM, 'COUNT', 'PERCENT'].map(value => ({ value, label: t(`events.form.quorumTypes.${value}`) })))

// the event as it was when the form opened: the page follows it live, changes of somebody else have to be a conflict
let base: EventDetail | null = null
watch(open, (isOpen) => {
  if (!isOpen) return
  errorMessage.value = null
  const event = base = props.event ?? null
  form.value = event?.management
    ? {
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
  if (form.value.quorumType === NO_QUORUM) return false
  const value = Number(form.value.quorumValue)
  return form.value.quorumValue === '' || !Number.isInteger(value) || value < 1 || value > quorumMax.value
})
const valid = computed(() => !!form.value.name.trim() && !!form.value.startsAt && !periodInvalid.value && !quorumInvalid.value)

const save = async () => {
  if (!valid.value || saving.value) return
  errorMessage.value = null
  const { quorumType, quorumValue, ...fields } = form.value
  const minutes = { chairperson: null, minuteTaker: null, convocation: null, dulyConvened: false, agendaAnnounced: false, proceedings: null }
  const body: EventInput = {
    ...(base ? eventInput(base) : { version: null, ...minutes }),
    ...fields,
    endsAt: fields.endsAt || null,
    quorumType: quorumType === NO_QUORUM ? null : quorumType,
    quorumValue: quorumType === NO_QUORUM ? null : Number(quorumValue)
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
