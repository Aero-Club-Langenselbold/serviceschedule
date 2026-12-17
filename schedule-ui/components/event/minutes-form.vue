<template>
  <section class="rounded-xl border border-default bg-default p-4" data-event-minutes>
    <div class="flex items-center gap-1">
      <h2 class="text-lg font-semibold text-highlighted">{{ $t('events.minutes.title') }}</h2>
      <HelpButton topic="events/manage#minutes" />
    </div>
    <p class="mt-1 text-sm text-muted">{{ $t(locked ? 'events.minutes.locked' : 'events.minutes.hint') }}</p>
    <form class="mt-4 space-y-5" @submit.prevent="save()">
      <div class="grid gap-4 sm:grid-cols-2">
        <UFormField :label="$t('events.minutes.chairperson')">
          <UInput v-model="form.chairperson" maxlength="150" class="w-full" :disabled="locked" data-event-chairperson />
        </UFormField>
        <UFormField :label="$t('events.minutes.minuteTaker')">
          <UInput v-model="form.minuteTaker" maxlength="150" class="w-full" :disabled="locked" data-event-minute-taker />
        </UFormField>
      </div>
      <UFormField :label="$t('events.minutes.convocation')" :help="$t('events.minutes.convocationHint')">
        <UInput v-model="form.convocation" maxlength="500" class="w-full" :disabled="locked" data-event-convocation />
      </UFormField>
      <USwitch v-model="form.dulyConvened" :label="$t('events.minutes.dulyConvened')" :disabled="locked" data-event-duly-convened />
      <USwitch
        v-model="form.agendaAnnounced" :label="$t('events.minutes.agendaAnnounced')" :description="$t('events.minutes.agendaAnnouncedHint')" :disabled="locked"
        data-event-agenda-announced
      />
      <UFormField :label="$t('events.minutes.proceedings')" :help="$t('events.minutes.proceedingsHint')">
        <UTextarea v-model="form.proceedings" :rows="5" :maxlength="10000" autoresize class="w-full" :disabled="locked" data-event-proceedings />
      </UFormField>
      <div v-if="!locked" class="flex justify-end">
        <UButton type="submit" icon="i-lucide-save" :label="$t('common.save')" :loading="saving" :disabled="!dirty" data-save-minutes />
      </div>
    </form>
  </section>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/**
 * What the minutes need besides attendance and votes. What was typed in stays when the event changes elsewhere on the page;
 * the page saves it with `saveIfDirty` before the event ends, afterwards nothing can be changed.
 */
const props = defineProps<{ event: EventDetail }>()
const emit = defineEmits<{ saved: [event: EventDetail], conflict: [] }>()

const { t } = useI18n()
const toast = useToast()

const read = () => {
  const { chairperson, minuteTaker, convocation, proceedings, ...switches } = minutesOf(props.event)
  return { chairperson: chairperson ?? '', minuteTaker: minuteTaker ?? '', convocation: convocation ?? '', proceedings: proceedings ?? '', ...switches }
}
const form = ref(read())
let loaded = JSON.stringify(form.value)
const saving = ref(false)
const locked = computed(() => props.event.status === 'ENDED')
const dirty = ref(false)
watch(form, () => { dirty.value = JSON.stringify(form.value) !== loaded }, { deep: true })

const reset = () => {
  form.value = read()
  loaded = JSON.stringify(form.value)
  dirty.value = false
}
// The event these details were read from. The page follows it live: once somebody else changed them while something is typed
// in here, the former version stays, so that saving reports the conflict instead of overwriting them.
let base = props.event
let warned = false
watch(() => props.event, (event) => {
  const untouched = JSON.stringify(minutesOf(event)) === JSON.stringify(minutesOf(base))
  if (!dirty.value || locked.value || untouched || warned) base = event
  warned = false
  if (!dirty.value || locked.value) reset()
})

const save = async () => {
  saving.value = true
  const { data, error } = await useAPI<EventDetail>(`/events/${props.event.id}`, { method: 'PUT', body: { ...eventInput(base), ...form.value } })
  saving.value = false
  if (error.value || !data.value) {
    const conflict = error.value?.statusCode === 409
    toast.add({ title: t(conflict ? 'events.conflictReloaded' : 'events.saveError'), icon: 'i-lucide-bomb', color: 'error' })
    if (conflict) {
      warned = true
      emit('conflict')
    }
    return false
  }
  dirty.value = false
  emit('saved', data.value)
  toast.add({ title: t('events.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
  return true
}

/** false: there was something to save and it failed. */
const saveIfDirty = async () => dirty.value ? await save() : true
defineExpose({ saveIfDirty })
</script>
