<template>
  <UCard :ui="{ root: 'rounded-xl' }" :data-interface="status.kind">
    <form class="space-y-4" @submit.prevent="save">
      <div class="flex flex-wrap items-start justify-between gap-3">
        <div class="min-w-0 space-y-1">
          <h3 class="font-semibold text-highlighted">{{ $t(`flightPrep.settings.kinds.${status.kind}.name`) }}</h3>
          <p class="text-sm text-muted">{{ $t(`flightPrep.settings.kinds.${status.kind}.hint`) }}</p>
        </div>
        <USwitch v-model="form.enabled" :label="$t('flightPrep.settings.enabled')" data-interface-enabled />
      </div>
      <Messages v-if="errorMessage || successMessage" :error-message="errorMessage" :success-message="successMessage" />
      <UAlert v-if="status.unreadable" color="error" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('flightPrep.settings.unreadable')" />

      <UFormField :label="$t('flightPrep.settings.address')" :help="custom ? $t('flightPrep.settings.defaultAddress', { address: status.defaultAddress }) : undefined" required>
        <UInput v-model="form.address" type="url" maxlength="500" autocomplete="off" class="w-full" data-interface-address />
      </UFormField>
      <UFormField v-if="status.keyUse !== 'NONE' && encryptionAvailable" :label="$t(status.keySet ? 'flightPrep.settings.newKey' : 'flightPrep.settings.key')" :help="keyHint">
        <UInput v-model="form.apiKey" type="password" maxlength="200" autocomplete="off" class="w-full" data-interface-key />
      </UFormField>

      <dl v-if="status.fetchedBy === 'SERVER'" class="space-y-1 text-sm" data-interface-state>
        <div v-if="status.keyUse !== 'NONE'" class="flex flex-wrap gap-x-2"><dt class="text-muted">{{ $t('flightPrep.settings.key') }}</dt><dd>{{ $t(status.keySet ? 'flightPrep.settings.keySet' : 'flightPrep.settings.keyMissing') }}</dd></div>
        <div class="flex flex-wrap gap-x-2"><dt class="text-muted">{{ $t('flightPrep.settings.lastSuccess') }}</dt><dd>{{ status.lastSuccessAt ? times(status.lastSuccessAt) : $t('flightPrep.settings.never') }}</dd></div>
        <div v-if="status.kind === 'OPENAIP' || status.kind === 'DWD'" class="flex flex-wrap gap-x-2"><dt class="text-muted">{{ $t('flightPrep.settings.dataLoaded') }}</dt><dd data-data-loaded>{{ status.dataLoadedAt ? times(status.dataLoadedAt) : $t('flightPrep.settings.never') }}</dd></div>
        <div v-if="status.lastError && status.lastErrorAt" class="flex flex-wrap gap-x-2 text-error" data-last-error>
          <dt>{{ $t('flightPrep.settings.lastError', { time: times(status.lastErrorAt) }) }}</dt><dd>{{ $t(`flightPrep.settings.errors.${status.lastError}`) }}</dd>
        </div>
      </dl>
      <p v-if="status.loading" class="flex items-center gap-2 text-sm" role="status" data-interface-loading>
        <UIcon name="i-lucide-loader-circle" class="size-4 animate-spin" />{{ $t('flightPrep.settings.loading') }}
      </p>

      <div class="flex flex-wrap gap-2">
        <UButton type="submit" icon="i-lucide-save" :label="$t('settings.save')" :loading="busy === 'save'" :disabled="!!busy || !changed" data-interface-save />
        <UButton v-if="status.fetchedBy !== 'LINK'" color="neutral" variant="outline" icon="i-lucide-plug-zap" :label="$t('flightPrep.settings.check')" :loading="busy === 'check'" :disabled="!!busy || changed || !ready" data-interface-check @click="check" />
        <UButton v-else :to="status.address" target="_blank" rel="noopener noreferrer" color="neutral" variant="outline" icon="i-lucide-external-link" :label="$t('flightPrep.settings.open')" />
        <UButton v-if="status.kind === 'OPENAIP'" color="neutral" variant="outline" icon="i-lucide-refresh-cw" :label="$t('flightPrep.settings.loadNow')" :loading="busy === 'load'" :disabled="!!busy || changed || !ready || status.loading" data-interface-load @click="loadNow" />
        <UButton v-if="custom" color="neutral" variant="ghost" icon="i-lucide-rotate-ccw" :label="$t('flightPrep.settings.reset')" :loading="busy === 'reset'" :disabled="!!busy" data-interface-reset @click="reset" />
        <ConfirmationDialog
          v-if="status.keySet" variant="ghost" color="error" icon="i-lucide-trash-2" :loading="busy === 'removeKey'" :button-label="$t('flightPrep.settings.removeKey')" :confirm-label="$t('flightPrep.settings.removeKey')"
          :abort-label="$t('common.cancel')" :tooltip="$t('flightPrep.settings.removeKey')" button-class="" :modal-title="$t('flightPrep.settings.removeKeyConfirm')" :on-confirm="removeKey"
        />
      </div>
    </form>
  </UCard>
</template>

<script lang="ts" setup>
import type { InterfaceError, Interfaces, InterfaceStatus } from '~/types/flight-preparation'

/** One interface: address, key, on or off, and how reading it went. A key is only sent, never shown. */
const props = defineProps<{ status: InterfaceStatus, encryptionAvailable: boolean }>()
const emit = defineEmits<{ changed: [interfaces: Interfaces] }>()

const { t } = useI18n()
const times = (instant: string) => formatTimes(instant, t('app.dateLocale'))

const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const busy = ref<string | null>(null)

const form = reactive({ address: '', apiKey: '', enabled: true })
const custom = computed(() => props.status.address !== props.status.defaultAddress)
const changed = computed(() => form.address.trim() !== props.status.address || !!form.apiKey.trim() || form.enabled !== props.status.enabled)
const ready = computed(() => props.status.enabled && !props.status.unreadable && (props.status.keyUse !== 'REQUIRED' || props.status.keySet))
// a stored key never goes to another address
const keyNeeded = computed(() => props.status.keySet && !form.apiKey.trim() && form.address.trim() !== props.status.address)
const keyHint = computed(() => t(keyNeeded.value ? 'flightPrep.settings.keyAgain' : props.status.keySet ? 'flightPrep.settings.keyStays' : props.status.keyUse === 'OPTIONAL' ? 'flightPrep.settings.keyOptional' : 'flightPrep.settings.keyRequired'))

// what is being typed stays while the state is only asked anew
watch(() => [props.status.address, props.status.enabled], () => Object.assign(form, { address: props.status.address, enabled: props.status.enabled }), { immediate: true })

const PATH = `/flight-preparation/settings/${props.status.kind}`

const run = async (name: string, action: () => Promise<void>) => {
  if (busy.value) return
  busy.value = name
  errorMessage.value = successMessage.value = null
  await action()
  busy.value = null
}

const change = async (path: string, method: 'PUT' | 'POST' | 'DELETE', success: string, body?: Record<string, unknown>) => {
  const { data, error } = await useAPI<Interfaces>(path, { method, body })
  if (error.value || !data.value) {
    const code = error.value?.statusCode
    errorMessage.value = t(code === 400 ? 'flightPrep.settings.invalid' : code === 428 ? 'flightPrep.settings.keyAgain' : code === 409 ? 'flightPrep.settings.notPossible' : 'settings.error')
    return
  }
  // forgets the key in the page
  form.apiKey = ''
  emit('changed', data.value)
  successMessage.value = t(success)
}

const save = () => run('save', async () => {
  if (keyNeeded.value) {
    errorMessage.value = t('flightPrep.settings.keyAgain')
    return
  }
  await change(PATH, 'PUT', 'flightPrep.settings.saved', { address: form.address.trim(), enabled: form.enabled, apiKey: form.apiKey.trim() })
})
const reset = () => run('reset', async () => {
  await change(PATH, 'DELETE', 'flightPrep.settings.resetDone')
  if (!errorMessage.value) form.address = props.status.defaultAddress
})
const removeKey = () => run('removeKey', () => change(`${PATH}/key`, 'DELETE', 'flightPrep.settings.keyRemoved'))
const loadNow = () => run('load', () => change('/flight-preparation/settings/aviation-data', 'POST', 'flightPrep.settings.loadStarted'))

/** What browsers load is checked by this browser, the server never asks there. */
const checkHere = async (): Promise<InterfaceError | null> => {
  try {
    const response = await fetch(props.status.address, { signal: AbortSignal.timeout(15_000), referrerPolicy: 'no-referrer', credentials: 'omit' })
    if (!response.ok) return response.status === 401 || response.status === 403 ? 'REFUSED' : response.status === 429 ? 'RATE_LIMITED' : response.status >= 500 ? 'UNREACHABLE' : 'INVALID'
    const content = await response.json()
    return (props.status.kind === 'BASE_MAP' ? content?.version === 8 && Array.isArray(content.layers) : Array.isArray(content?.tiles)) ? null : 'INVALID'
  } catch (error) {
    return error instanceof SyntaxError ? 'INVALID' : 'UNREACHABLE'
  }
}

const check = () => run('check', async () => {
  let result: InterfaceError | null
  if (props.status.fetchedBy === 'BROWSER') {
    result = await checkHere()
  } else {
    const { data, error } = await useAPI<{ error: InterfaceError | null }>(`${PATH}/check`, { method: 'POST' })
    if (error.value || !data.value) {
      errorMessage.value = t('settings.error')
      return
    }
    result = data.value.error
    // with the time of this attempt
    const { data: interfaces } = await useAPI<Interfaces>('/flight-preparation/settings', { method: 'GET' })
    if (interfaces.value) emit('changed', interfaces.value)
  }
  if (result) errorMessage.value = t(`flightPrep.settings.errors.${result}`)
  else successMessage.value = t('flightPrep.settings.works')
})
</script>
