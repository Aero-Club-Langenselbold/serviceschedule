<template>
  <UAlert
    v-if="isImpersonating || isAsClub" icon="i-lucide-user-lock" color="warning" variant="subtle" :title="$t('events.join.blocked')" :description="$t('events.join.blockedHint')"
    data-join-blocked
  />
  <form v-else class="space-y-4" data-join-form @submit.prevent="join()">
    <UAlert v-if="errorMessage" :description="errorMessage" icon="i-lucide-circle-alert" color="error" variant="subtle" role="alert" data-join-error />
    <p class="text-sm text-muted" data-join-privacy>
      {{ $t('events.join.privacy') }}
      <ULink v-if="privacyUrl" :to="privacyUrl" target="_blank" rel="noopener" class="underline">{{ $t('events.join.privacyLink') }}</ULink>
    </p>
    <UButton v-if="fromList" icon="i-lucide-log-in" :label="$t('events.join.button')" :loading="joining" size="lg" data-join-from-list @click="join(`/events/${fromList}/join`)" />
    <div v-else class="flex flex-col gap-3 sm:flex-row sm:items-end">
      <UFormField :label="$t('events.join.code')" class="flex-1">
        <!-- no maxlength: spaces and hyphens may be typed in -->
        <UInput
          v-model="typed" class="w-full" size="lg" autocomplete="off" autocapitalize="characters" spellcheck="false" placeholder="ABCD 2345"
          :ui="{ base: 'font-mono uppercase tracking-widest' }" data-join-code
        />
      </UFormField>
      <UButton type="submit" icon="i-lucide-log-in" :label="$t('events.join.button')" :loading="joining" :disabled="!typed.trim()" size="lg" class="justify-center" data-join-submit />
    </div>
  </form>
</template>

<script lang="ts" setup>
import type { EventDetail } from '~/types/event'

/** Joins an event with its code or, where the event allows it, without one (`fromList`: its id). */
const props = defineProps<{ fromList?: string, code?: string }>()
const emit = defineEmits<{ joined: [event: EventDetail] }>()

const { t } = useI18n()
// taking part is personal: the backend refuses it while working as somebody else
const { isImpersonating, isAsClub } = storeToRefs(useUserStore())

const typed = ref(props.code ?? '')
const joining = ref(false)
const errorMessage = ref<string | null>(null)
const privacyUrl = ref<string | null>(null)

const REASONS: Record<number, string> = { 403: 'notMember', 404: 'wrongCode', 409: 'notRunning', 429: 'locked' }

const join = async (path = '/events/join') => {
  if (joining.value) return
  joining.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<EventDetail>(path, { method: 'POST', ...(props.fromList ? {} : { body: { code: typed.value.trim() } }) })
  joining.value = false
  if (error.value || !data.value) {
    errorMessage.value = t(`events.join.error.${REASONS[error.value?.statusCode ?? 0] ?? 'failed'}`)
    return
  }
  emit('joined', data.value)
}

onMounted(async () => {
  const { data } = await useAPI<{ privacyUrl: string | null }>('/events/join', { method: 'GET' })
  privacyUrl.value = data.value?.privacyUrl ?? null
})
</script>
