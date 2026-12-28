<template>
  <section class="rounded-xl border border-default bg-default p-4" data-registrations>
    <div class="flex flex-wrap items-center gap-2">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.activity.participants') }}</h2>
      <HelpButton v-if="manage" topic="events/activity-manage#registrations" />
      <div v-if="changeable" class="flex flex-wrap gap-2 sm:ms-auto">
        <UButton color="neutral" variant="outline" icon="i-lucide-user-plus" :label="$t('events.activity.enter')" data-add-registration @click="openAdd" />
        <UButton icon="i-lucide-mail-plus" :label="$t('events.activity.invite')" data-invite @click="inviteOpen = true" />
      </div>
    </div>
    <dl class="mt-4 grid grid-cols-2 gap-4 sm:grid-cols-4" aria-live="polite">
      <div data-accepted>
        <dt class="text-sm text-muted">{{ $t('events.activity.answers.ACCEPTED') }}</dt>
        <dd class="text-2xl font-semibold text-highlighted">{{ activity.accepted }}</dd>
        <dd v-if="activity.companions" class="text-sm text-muted">{{ $t('events.activity.plusCompanions', activity.companions) }}</dd>
      </div>
      <div data-maybe>
        <dt class="text-sm text-muted">{{ $t('events.activity.answers.MAYBE') }}</dt>
        <dd class="text-2xl font-semibold text-highlighted">{{ activity.maybe }}</dd>
      </div>
      <template v-if="manage">
        <div v-for="status in (['INVITED', 'DECLINED'] as const)" :key="status" :data-count="status">
          <dt class="text-sm text-muted">{{ $t(`events.activity.answers.${status}`) }}</dt>
          <dd class="text-2xl font-semibold text-highlighted">{{ registrations.filter(registration => registration.status === status).length }}</dd>
        </div>
      </template>
    </dl>

    <p v-if="!activity.namesVisible" class="mt-4 text-sm text-muted" data-names-hidden>{{ $t('events.activity.namesHidden') }}</p>
    <p v-else-if="failed" class="mt-4 text-sm text-error" role="alert">{{ $t('events.loadError') }}</p>
    <p v-else-if="loaded && !registrations.length" class="mt-4 text-sm text-muted" data-no-registrations>{{ $t(manage ? 'events.activity.nobodyInvited' : 'events.activity.nobody') }}</p>
    <template v-else>
      <p v-if="unreachable" class="mt-4 text-sm text-muted" data-unreachable>{{ $t('events.activity.unreachable', unreachable) }}</p>
      <ul class="mt-3 divide-y divide-default">
        <li v-for="registration in sorted" :key="registration.id" class="flex flex-wrap items-center gap-x-3 gap-y-1 py-2.5" :data-registration="registration.id">
          <div class="min-w-0 flex-1 text-sm">
            <p class="font-medium text-highlighted wrap-anywhere">{{ registration.name }}</p>
            <p v-if="manage" class="text-muted">
              {{ [registration.answeredAt ? $t('events.activity.answeredAt', { time: formatInstant(registration.answeredAt) }) : null,
                  registration.invited === false ? $t('events.activity.selfRegistered') : null, registration.reachable === false ? $t('events.activity.neverSignedIn') : null].filter(Boolean).join(' · ') }}
            </p>
          </div>
          <span v-if="registration.companions" class="text-sm text-muted">{{ $t('events.activity.plusCompanions', registration.companions) }}</span>
          <UBadge :color="answerColor(registration.status)" variant="subtle">{{ answerLabel(registration.status) }}</UBadge>
          <div v-if="changeable" class="flex gap-1">
            <UButton color="neutral" variant="ghost" icon="i-lucide-pencil" :aria-label="`${$t('common.edit')}: ${registration.name}`" data-edit-registration @click="openEdit(registration)" />
            <ConfirmationDialog
              variant="ghost" color="error" icon="i-lucide-trash-2" :loading="false" :button-label="undefined" button-class="" :tooltip="$t('events.activity.remove')"
              :modal-title="$t('events.activity.removeConfirm', { name: registration.name })" :confirm-label="$t('events.activity.remove')" :abort-label="$t('common.cancel')"
              :on-confirm="() => remove(registration)"
            />
          </div>
        </li>
      </ul>
    </template>

    <EventInvite v-if="changeable" v-model:open="inviteOpen" :event="event" @invited="emit('reload')" />

    <UModal v-model:open="addOpen" :title="$t('events.activity.enterTitle')" :description="$t('events.activity.enterHint')">
      <template #body>
        <div class="space-y-4">
          <UAlert v-if="errorMessage" color="error" variant="subtle" icon="i-lucide-circle-alert" :description="errorMessage" role="alert" data-registration-error />
          <UFormField :label="$t('events.activity.companions')" class="sm:max-w-xs">
            <UInput v-model="form.companions" type="number" min="0" max="20" class="w-full" data-add-companions />
          </UFormField>
          <EventMemberSearch ref="search" :event-id="event.id" entering activity :busy="busy" @choose="add" />
        </div>
      </template>
    </UModal>

    <UModal v-model:open="editOpen" :title="$t('events.activity.correctTitle', { name: edited?.name })">
      <template #body>
        <form id="registration-form" class="space-y-4" novalidate @submit.prevent="correct">
          <UAlert v-if="errorMessage" color="error" variant="subtle" icon="i-lucide-circle-alert" :description="errorMessage" role="alert" data-registration-error />
          <UFormField :label="$t('events.activity.answerOf')">
            <URadioGroup v-model="form.status" :items="statusItems" data-edit-status />
          </UFormField>
          <UFormField v-if="form.status !== 'DECLINED'" :label="$t('events.activity.companions')" class="sm:max-w-xs">
            <UInput v-model="form.companions" type="number" min="0" max="20" class="w-full" data-edit-companions />
          </UFormField>
        </form>
      </template>
      <template #footer>
        <div class="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="editOpen = false" />
          <UButton type="submit" form="registration-form" :label="$t('common.save')" :loading="!!busy" :disabled="companionsInvalid" data-save-registration />
        </div>
      </template>
    </UModal>
  </section>
</template>

<script lang="ts" setup>
import type { EventCandidate, EventDetail, Registration, RegistrationStatus } from '~/types/event'

/**
 * Who comes to an activity: the numbers for everybody, the names for who comes (perhaps) as well. `manage`: for organizers, with
 * everybody invited, to invite, enter, correct and remove. Loaded anew with every change of the event, `reload` asks for one.
 */
const props = defineProps<{ event: EventDetail, manage?: boolean }>()
const emit = defineEmits<{ reload: [] }>()

const { t } = useI18n()
const toast = useToast()
const { answerLabel, answerColor, formatInstant } = useEvents()

const path = `/events/${props.event.id}/registrations`
const activity = computed(() => props.event.activity!)
const changeable = computed(() => !!props.manage && !activity.value.cancelledAt)
const registrations = ref<Registration[]>([])
const loaded = ref(false)
const failed = ref(false)

const ORDER: RegistrationStatus[] = ['ACCEPTED', 'MAYBE', 'INVITED', 'DECLINED']
const sorted = computed(() => [...registrations.value].sort((a, b) => ORDER.indexOf(a.status) - ORDER.indexOf(b.status)))
const unreachable = computed(() => registrations.value.filter(registration => registration.reachable === false).length)

let request = 0
const load = async () => {
  if (!activity.value.namesVisible) {
    registrations.value = []
    return
  }
  const current = ++request
  const { data, error } = await useAPI<Registration[]>(path, { method: 'GET' })
  // the answer of a change is newer
  if (current !== request) return
  failed.value = !!error.value && !loaded.value
  registrations.value = data.value ?? registrations.value
  loaded.value ||= !error.value
}
watch(() => props.event, load, { immediate: true })

// --- changes

const inviteOpen = ref(false)
const addOpen = ref(false)
const editOpen = ref(false)
const edited = ref<Registration | null>(null)
const search = ref<{ clear: () => void } | null>(null)
const busy = ref<string | null>(null)
const errorMessage = ref<string | null>(null)
const form = ref({ status: 'ACCEPTED' as RegistrationStatus, companions: 0 as string | number })
const statusItems = computed(() => (['ACCEPTED', 'MAYBE', 'DECLINED'] as const).map(value => ({ value, label: answerLabel(value) })))
const companionsInvalid = computed(() => {
  const value = Number(form.value.companions)
  return form.value.companions === '' || !Number.isInteger(value) || value < 0 || value > 20
})

const openAdd = () => {
  form.value = { status: 'ACCEPTED', companions: 0 }
  errorMessage.value = null
  addOpen.value = true
}
const openEdit = (registration: Registration) => {
  edited.value = registration
  form.value = { status: registration.status === 'INVITED' ? 'ACCEPTED' : registration.status, companions: registration.companions }
  errorMessage.value = null
  editOpen.value = true
}

/** Every change answers the whole list. */
const send = async (id: string, url: string, options: { method: 'POST' | 'PUT' | 'DELETE', body?: object }) => {
  if (busy.value) return false
  busy.value = id
  errorMessage.value = null
  const { data, error } = await useAPI<Registration[]>(url, options)
  busy.value = null
  if (error.value || !data.value) {
    errorMessage.value = t(error.value?.statusCode === 409 ? 'events.activity.full' : 'events.saveError')
    if (error.value?.statusCode === 409 || error.value?.statusCode === 404) emit('reload')
    return false
  }
  request++
  registrations.value = data.value
  // the numbers belong to the event
  emit('reload')
  return true
}

const add = async (member: EventCandidate) => {
  if (companionsInvalid.value) {
    errorMessage.value = t('settings.events.range', { min: 0, max: 20 })
    return
  }
  if (await send(member.id, path, { method: 'POST', body: { participantId: member.id, companions: Number(form.value.companions) } })) {
    toast.add({ title: t('events.attendance.enteredDone', { name: member.name }), icon: 'i-lucide-circle-check', color: 'primary' })
    form.value.companions = 0
    search.value?.clear()
  }
}
const correct = async () => {
  if (companionsInvalid.value) return
  const { status, companions } = form.value
  if (await send(edited.value!.id, `${path}/${edited.value!.id}`, { method: 'PUT', body: { status, companions: status === 'DECLINED' ? 0 : Number(companions) } })) editOpen.value = false
}
const remove = async (registration: Registration) => {
  if (!await send(registration.id, `${path}/${registration.id}`, { method: 'DELETE' })) toast.add({ title: t('events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
}
</script>
