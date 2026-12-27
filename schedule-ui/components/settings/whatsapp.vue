<template>
  <UCard :ui="{ root: 'rounded-xl' }" data-whatsapp>
    <div class="space-y-5">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.whatsapp.title') }}</h2>
          <HelpButton topic="settings/administration#whatsapp" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.whatsapp.description') }}</p>
      </div>
      <Messages :error-message="errorMessage" :success-message="successMessage" />

      <template v-if="status">
        <div class="flex flex-wrap items-center gap-3">
          <UBadge :color="status.keySet ? 'success' : 'neutral'" variant="subtle" size="lg" :label="$t(status.keySet ? 'settings.whatsapp.active' : 'settings.whatsapp.inactive')" data-whatsapp-state />
          <ConfirmationDialog
            v-if="status.keySet"
            variant="outline"
            color="error"
            icon="i-lucide-trash-2"
            :loading="removing"
            :button-label="$t('settings.whatsapp.remove')"
            :confirm-label="$t('settings.whatsapp.remove')"
            :abort-label="$t('common.cancel')"
            :tooltip="$t('settings.whatsapp.removeHint')"
            button-class=""
            :modal-title="$t('settings.whatsapp.removeConfirm')"
            :on-confirm="remove"
          />
        </div>
        <UAlert v-if="status.unreadable" color="error" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('settings.whatsapp.unreadable')" data-whatsapp-unreadable />
        <UAlert v-if="!status.encryptionAvailable" color="warning" variant="subtle" icon="i-lucide-lock-open" :description="$t('settings.vf.noEncryption')" data-whatsapp-no-encryption />
        <form v-else class="space-y-4" data-whatsapp-form @submit.prevent="save">
          <UFormField :label="$t('settings.whatsapp.url')" :help="$t('settings.whatsapp.urlHint')" required>
            <UInput v-model="form.url" type="url" maxlength="255" autocomplete="off" class="w-full" data-whatsapp-input="url" />
          </UFormField>
          <UFormField :label="$t(status.keySet ? 'settings.whatsapp.newApiKey' : 'settings.whatsapp.apiKey')" :help="status.keySet ? $t('settings.whatsapp.apiKeyHint') : undefined" required>
            <UInput v-model="form.apiKey" type="password" maxlength="100" autocomplete="off" class="w-full" data-whatsapp-input="apiKey" />
          </UFormField>
          <UFormField :label="$t('settings.whatsapp.appUrl')" :help="$t('settings.whatsapp.appUrlHint')" required>
            <UInput v-model="form.appUrl" type="url" maxlength="200" autocomplete="off" placeholder="https://" class="w-full" data-whatsapp-input="appUrl" />
          </UFormField>
          <UAlert v-if="form.appUrl.trim() && !isLinkable(form.appUrl)" color="warning" variant="subtle" icon="i-lucide-unlink" :description="$t('settings.whatsapp.notLinkable')" data-whatsapp-not-linkable />
          <UButton block size="lg" :label="$t('settings.save')" type="submit" :loading="saving" :disabled="!complete" />
        </form>
      </template>
    </div>
  </UCard>
</template>

<script lang="ts" setup>
/**
 * The WhatsApp gateway of the club (administrators): with one, notifications also go to the mobile numbers of the
 * members. The key is write only and has to be entered again with every change, so it never goes to a new address unnoticed.
 */
type WhatsAppStatus = {
  url: string | null
  appUrl: string | null
  keySet: boolean
  encryptionAvailable: boolean
  unreadable: boolean
}

const { t } = useI18n()

const status = ref<WhatsAppStatus | null>(null)
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const saving = ref(false)
const removing = ref(false)

const form = reactive({ url: '', apiKey: '', appUrl: '' })
const complete = computed(() => !!form.url.trim() && !!form.apiKey.trim() && !!form.appUrl.trim())

/** WhatsApp only turns addresses with a domain into links, not "localhost", the name of a computer or an IP address. */
const isLinkable = (address: string) => {
  try {
    const { protocol, hostname } = new URL(address.trim())
    return /^https?:$/.test(protocol) && /\.[a-z][a-z0-9-]+$/i.test(hostname)
  } catch {
    return false
  }
}

// where the administrator has opened the application, if members can do so too
const ownAddress = () => {
  const address = window.location.origin + useRuntimeConfig().app.baseURL.replace(/\/$/, '')
  return isLinkable(address) ? address : ''
}

const applyStatus = (value: WhatsAppStatus) => {
  status.value = value
  // forgets the key in the page
  Object.assign(form, { url: value.url ?? '', apiKey: '', appUrl: value.appUrl ?? ownAddress() })
}

const request = async (method: 'PUT' | 'DELETE', success: string, body?: Record<string, string>) => {
  errorMessage.value = null
  successMessage.value = null
  const { data, error } = await useAPI<WhatsAppStatus>('/settings/whatsapp', { method, body })
  if (error.value || !data.value) {
    const statusCode = error.value?.statusCode
    errorMessage.value = t(statusCode === 400 ? 'settings.whatsapp.invalid' : statusCode === 409 ? 'settings.vf.noEncryption' : 'settings.error')
    return
  }
  applyStatus(data.value)
  successMessage.value = t(success)
}

const save = async () => {
  if (!complete.value || saving.value) {
    return
  }
  saving.value = true
  await request('PUT', 'settings.whatsapp.saved', { url: form.url.trim(), apiKey: form.apiKey.trim(), appUrl: form.appUrl.trim() })
  saving.value = false
}

const remove = async () => {
  removing.value = true
  await request('DELETE', 'settings.whatsapp.removed')
  removing.value = false
}

onMounted(async () => {
  const { data, error } = await useAPI<WhatsAppStatus>('/settings/whatsapp', { method: 'GET' })
  if (error.value || !data.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  applyStatus(data.value)
})
</script>
