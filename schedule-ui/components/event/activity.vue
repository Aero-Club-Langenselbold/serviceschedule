<template>
  <div class="space-y-6" data-activity>
    <UAlert v-if="activity.cancelledAt" color="error" variant="subtle" icon="i-lucide-calendar-x" :title="$t('events.activity.cancelledTitle')" :description="$t('events.activity.cancelledAt', { time: formatInstant(activity.cancelledAt) })" data-activity-cancelled />

    <section v-if="!activity.cancelledAt || own" class="rounded-xl border border-default bg-default p-4" data-own-registration>
      <h2 class="flex flex-wrap items-center gap-2 text-lg font-semibold text-highlighted" role="status">
        {{ $t(activity.registrationOpen ? 'events.activity.question' : 'events.activity.yourAnswer') }}
        <UBadge v-if="own" :color="answerColor(own.status)" variant="subtle" data-own-status>
          {{ $t(`events.activity.own.${own.status}`) }}<template v-if="own.companions"> · {{ $t('events.activity.withCompanions', own.companions) }}</template>
        </UBadge>
      </h2>

      <p v-if="!activity.registrationOpen" class="mt-1 text-sm text-muted" data-registration-closed>{{ $t(own ? 'events.activity.closed' : 'events.activity.closedWithout') }}</p>
      <p v-else-if="!ownSession" class="mt-1 text-sm text-muted" data-not-own-session>{{ $t('events.activity.ownSession') }}</p>
      <p v-else-if="!own && !activity.selfRegistration" class="mt-1 text-sm text-muted" data-invited-only>{{ $t('events.activity.invitedOnly') }}</p>
      <template v-else>
        <p class="mt-1 text-sm text-muted">{{ deadline }}</p>
        <UAlert v-if="errorMessage" class="mt-3" color="error" variant="subtle" icon="i-lucide-circle-alert" :description="errorMessage" role="alert" data-answer-error />
        <UFormField :label="$t('events.activity.companions')" :help="$t('events.activity.companionsHint')" class="mt-4 sm:max-w-xs" :error="companionsInvalid ? $t('settings.events.range', { min: 0, max: MAX_COMPANIONS }) : undefined">
          <UInput v-model="companions" type="number" min="0" :max="MAX_COMPANIONS" class="w-full" data-companions />
        </UFormField>
        <div class="mt-4 flex flex-wrap gap-3">
          <UButton
            v-for="answer in answers" :key="answer.status" :icon="answer.icon" :label="$t(`events.activity.answer.${answer.status}`)" :color="answerColor(answer.status)"
            :variant="own?.status === answer.status ? 'solid' : 'outline'" :aria-pressed="own?.status === answer.status" :loading="busy === answer.status" :disabled="!!busy || companionsInvalid"
            :data-answer="answer.status" @click="send(answer.status)"
          />
          <UButton v-if="own && !own.invited" color="neutral" variant="ghost" icon="i-lucide-undo-2" :label="$t('events.activity.withdraw')" :loading="busy === 'WITHDRAW'" :disabled="!!busy" data-withdraw @click="send(null)" />
        </div>
        <p v-if="own && Number(companions) !== own.companions && own.status !== 'INVITED'" class="mt-3 text-sm text-muted" data-companions-unsaved>{{ $t('events.activity.companionsUnsaved') }}</p>
      </template>
    </section>

    <EventActivityDetails :event="event" />
    <EventRegistrations :event="event" />
  </div>
</template>

<script lang="ts" setup>
import type { EventDetail, RegistrationStatus } from '~/types/event'

/** An activity as every member sees it, with the own answer. `reload`: the answer was refused, somebody else changed something. */
const props = defineProps<{ event: EventDetail, ownSession: boolean }>()
const emit = defineEmits<{ changed: [event: EventDetail], reload: [] }>()

const { t, locale } = useI18n()
const toast = useToast()
const { answerColor, formatInstant } = useEvents()

const MAX_COMPANIONS = 20
const activity = computed(() => props.event.activity!)
const own = computed(() => activity.value.own)
const busy = ref<RegistrationStatus | 'WITHDRAW' | null>(null)
const errorMessage = ref<string | null>(null)

const companions = ref<string | number>(0)
// what was typed in stays when the page follows a change of somebody else
watch(() => own.value?.companions, (value) => { companions.value = value ?? 0 }, { immediate: true })
const companionsInvalid = computed(() => companions.value === '' || !Number.isInteger(Number(companions.value)) || Number(companions.value) < 0 || Number(companions.value) > MAX_COMPANIONS)

const deadline = computed(() => activity.value.registrationUntil
  ? t('events.activity.answerUntil', { date: formatDay(activity.value.registrationUntil, locale.value) }) : t('events.activity.answerUntilStart'))

// who was not invited withdraws the registration instead of declining
const answers = computed(() => ([
  { status: 'ACCEPTED', icon: 'i-lucide-check' }, { status: 'MAYBE', icon: 'i-lucide-circle-help' }, { status: 'DECLINED', icon: 'i-lucide-x' }
] as const).filter(answer => answer.status !== 'DECLINED' || own.value?.invited))

/** null: withdraws the registration */
const send = async (status: RegistrationStatus | null) => {
  busy.value = status ?? 'WITHDRAW'
  errorMessage.value = null
  const path = `/events/${props.event.id}/registrations/me`
  const { data, error } = status
    ? await useAPI<EventDetail>(path, { method: 'PUT', body: { status, companions: Number(companions.value) } })
    : await useAPI<EventDetail>(path, { method: 'DELETE' })
  busy.value = null
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode === 409 ? 'events.activity.refused' : error.value?.statusCode === 403 ? 'events.activity.notAllowed' : 'events.saveError')
    emit('reload')
    return
  }
  emit('changed', data.value)
  companions.value = data.value.activity?.own?.companions ?? 0
  toast.add({ title: t(status ? `events.activity.answered.${status}` : 'events.activity.withdrawn'), icon: 'i-lucide-circle-check', color: 'primary' })
}
</script>
