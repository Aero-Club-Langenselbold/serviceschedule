<template>
  <UCard :ui="{ root: 'rounded-xl' }" class="max-w-xl" data-vf-api-key>
    <div class="space-y-5">
      <div class="space-y-1">
        <div class="flex items-center gap-1">
          <h2 class="text-lg font-semibold text-highlighted">{{ $t('settings.vf.title') }}</h2>
          <HelpButton topic="settings/administration#vereinsflieger" />
        </div>
        <p class="text-sm text-muted">{{ $t('settings.vf.description') }}</p>
      </div>
      <Messages :error-message="errorMessage" :success-message="successMessage" />

      <template v-if="status">
        <div class="flex flex-wrap items-center gap-3">
          <UBadge :color="sourceColor" variant="subtle" size="lg" :label="$t('settings.vf.source.' + status.source)" data-vf-source />
          <ConfirmationDialog
            v-if="status.source === 'DATABASE'"
            variant="outline"
            color="error"
            icon="i-lucide-trash-2"
            :loading="removing"
            :button-label="$t('settings.vf.remove')"
            :confirm-label="$t('settings.vf.remove')"
            :abort-label="$t('common.cancel')"
            :tooltip="$t('settings.vf.removeHint')"
            button-class=""
            :modal-title="$t('settings.vf.removeConfirm')"
            :on-confirm="remove"
          />
        </div>
        <UAlert v-if="status.unreadable" color="error" variant="subtle" icon="i-lucide-triangle-alert" :description="$t('settings.vf.unreadable')" data-vf-unreadable />
        <UAlert
          v-if="status.source !== 'NONE' && !questionSet"
          color="error"
          variant="subtle"
          icon="i-lucide-triangle-alert"
          :description="$t('settings.vf.question.missingActive')"
          data-vf-question-missing-active
        />

        <!-- required before a key can be stored: asked at the Vereinsflieger sign in before anything goes to Vereinsflieger -->
        <form class="space-y-4" data-vf-question-form @submit.prevent="saveQuestion">
          <div class="space-y-1">
            <h3 class="font-semibold text-highlighted">{{ $t('settings.vf.question.title') }}</h3>
            <p class="text-sm text-muted">{{ $t('settings.vf.question.hint') }}</p>
          </div>
          <UFormField :label="$t('settings.vf.question.question')" required>
            <UInput v-model="questionForm.question" maxlength="200" class="w-full" data-vf-question-input="question" />
          </UFormField>
          <UFormField :label="$t('settings.vf.question.answer')" required>
            <UInput v-model="questionForm.answer" maxlength="100" autocomplete="off" class="w-full" data-vf-question-input="answer" />
          </UFormField>
          <UButton block size="lg" variant="outline" icon="i-lucide-message-circle-question" :label="$t('settings.vf.question.save')" type="submit" :loading="savingQuestion" :disabled="!questionComplete" />
        </form>

        <USeparator />

        <UAlert
          v-if="!status.encryptionAvailable"
          color="warning"
          variant="subtle"
          icon="i-lucide-lock-open"
          :description="$t('settings.vf.noEncryption')"
          data-vf-no-encryption
        />

        <p v-else-if="!questionSet" class="text-sm text-muted" data-vf-question-missing>{{ $t('settings.vf.question.missing') }}</p>
        <form v-else class="space-y-4" data-vf-form @submit.prevent="save">
          <UFormField :label="status.source === 'NONE' ? $t('settings.vf.apiKey') : $t('settings.vf.newApiKey')" required>
            <UInput v-model="form.apiKey" type="password" autocomplete="off" class="w-full" data-vf-input="apiKey" />
          </UFormField>
          <p class="text-sm text-muted">{{ $t('settings.vf.testHint') }}</p>
          <UFormField :label="$t('settings.vf.username')" required>
            <UInput v-model="form.username" type="email" autocomplete="off" class="w-full" data-vf-input="username" />
          </UFormField>
          <UFormField :label="$t('settings.vf.password')" required>
            <UInput v-model="form.password" type="password" autocomplete="off" class="w-full" data-vf-input="password" />
          </UFormField>
          <UFormField :label="$t('login.authSecret')">
            <UInput v-model="form.authSecret" type="text" inputmode="numeric" autocomplete="one-time-code" class="w-full" data-vf-input="authSecret" />
          </UFormField>
          <UButton block size="lg" icon="i-lucide-shield-check" :label="$t('settings.vf.save')" type="submit" :loading="saving" :disabled="!complete" />
        </form>
      </template>
    </div>
  </UCard>
</template>

<script lang="ts" setup>
/**
 * The Vereinsflieger sign in (administrators): security question and API key. The key is write only: the backend never
 * returns it, only where it comes from. A new key is stored after a test sign in with the administrator's own
 * Vereinsflieger account, and only once the security question is set (the backend enforces both).
 */
type VfApiKeyStatus = {
  source: 'DATABASE' | 'NONE'
  encryptionAvailable: boolean
  unreadable: boolean
  securityQuestion: string | null
  securityAnswer: string | null
}

const { t } = useI18n()
const { user } = storeToRefs(useUserStore())
const loginOptionsStore = useLoginOptionsStore()

const status = ref<VfApiKeyStatus | null>(null)
const errorMessage = ref<string | null>(null)
const successMessage = ref<string | null>(null)
const saving = ref(false)
const removing = ref(false)

const emptyForm = () => ({ apiKey: '', username: user.value?.username ?? '', password: '', authSecret: '' })
const form = reactive(emptyForm())
const complete = computed(() => !!form.apiKey.trim() && !!form.username.trim() && !!form.password)

const questionForm = reactive({ question: '', answer: '' })
const savingQuestion = ref(false)
const questionComplete = computed(() => !!questionForm.question.trim() && !!questionForm.answer.trim())
const questionSet = computed(() => !!status.value?.securityQuestion && !!status.value?.securityAnswer)

const applyStatus = (value: VfApiKeyStatus) => {
  status.value = value
  questionForm.question = value.securityQuestion ?? ''
  questionForm.answer = value.securityAnswer ?? ''
}

const sourceColor = computed(() => status.value?.source === 'DATABASE' ? 'success' : 'neutral')

const fetchStatus = async () => {
  const { data, error } = await useAPI<VfApiKeyStatus>('/settings/vf-api-key', { method: 'GET' })
  if (error.value || !data.value) {
    errorMessage.value = t('settings.loadError')
    return
  }
  applyStatus(data.value)
}

const saveQuestion = async () => {
  if (!questionComplete.value || savingQuestion.value) {
    return
  }
  errorMessage.value = null
  successMessage.value = null
  savingQuestion.value = true
  const { data, error } = await useAPI<VfApiKeyStatus>('/settings/vf-api-key/security-question', {
    method: 'PUT',
    body: { question: questionForm.question.trim(), answer: questionForm.answer.trim() }
  })
  savingQuestion.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('settings.error')
    return
  }
  applyStatus(data.value)
  successMessage.value = t('settings.vf.question.saved')
  // the login page shows the question
  await loginOptionsStore.fetchLoginOptions()
}

const saveError = (statusCode?: number) => {
  switch (statusCode) {
    case 400: return t('settings.vf.testFailed')
    case 409: return t('settings.vf.noEncryption')
    case 428: return t('settings.vf.question.missing')
    case 502: return t('settings.vf.unreachable')
    default: return t('settings.error')
  }
}

const save = async () => {
  if (!complete.value || saving.value) {
    return
  }
  errorMessage.value = null
  successMessage.value = null
  saving.value = true
  const { data, error } = await useAPI<VfApiKeyStatus>('/settings/vf-api-key', {
    method: 'PUT',
    body: { apiKey: form.apiKey.trim(), username: form.username.trim(), password: form.password, authSecret: form.authSecret || null }
  })
  saving.value = false
  if (error.value || !data.value) {
    errorMessage.value = saveError(error.value?.statusCode)
    return
  }
  applyStatus(data.value)
  // forget the key and the credentials in the page
  Object.assign(form, emptyForm())
  successMessage.value = t('settings.vf.saved')
  await loginOptionsStore.fetchLoginOptions()
}

const remove = async () => {
  errorMessage.value = null
  successMessage.value = null
  removing.value = true
  const { data, error } = await useAPI<VfApiKeyStatus>('/settings/vf-api-key', { method: 'DELETE' })
  removing.value = false
  if (error.value || !data.value) {
    errorMessage.value = t('settings.error')
    return
  }
  applyStatus(data.value)
  successMessage.value = t('settings.vf.removed')
  await loginOptionsStore.fetchLoginOptions()
}

onMounted(fetchStatus)
</script>
