<template>
  <section v-if="status?.eligible" class="rounded-xl border border-default bg-default p-4" data-admin-access>
    <div class="flex items-start justify-between gap-3">
      <div>
        <div class="flex items-center gap-1">
          <h2 class="font-semibold text-highlighted">{{ $t('adminAccess.title') }}</h2>
          <HelpButton topic="login/admin#own" />
        </div>
        <p class="mt-1 text-sm text-muted">{{ $t('adminAccess.description') }}</p>
      </div>
      <UBadge
        :color="status.configured ? 'success' : 'neutral'" variant="subtle" class="shrink-0"
        :label="status.configured ? $t('adminAccess.configured') : $t('adminAccess.notConfigured')" data-admin-access-state
      />
    </div>

    <UAlert v-if="!status.encryptionAvailable" class="mt-4" color="warning" variant="subtle" icon="i-lucide-lock-open" :description="$t('adminAccess.noEncryption')" data-admin-access-no-encryption />
    <UButton
      v-else-if="!editing" class="mt-4" icon="i-lucide-shield-check" color="neutral" variant="outline"
      :label="status.configured ? $t('adminAccess.change') : $t('adminAccess.setup')" :loading="starting" data-admin-access-start @click="start"
    />
    <form v-else class="mt-5 space-y-5" @submit.prevent="save">
      <Messages :error-message="errorMessage" :success-message="null" />
      <template v-if="status.configured || status.passwordRequired">
        <UFormField :label="$t('adminAccess.currentPassword')">
          <UInput v-model="currentPassword" type="password" autocomplete="current-password" class="w-full" data-current-password />
        </UFormField>
        <UFormField v-if="status.configured" :label="$t('adminAccess.currentCode')">
          <UInput v-model="currentTotp" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="7" trailing-icon="i-lucide-key" class="w-full" data-current-code />
        </UFormField>
        <USeparator />
      </template>
      <AdminAccessNewPassword v-model="password" v-model:touched="passwordTouched" :label="status.configured ? $t('adminAccess.newPasswordOptional') : $t('adminAccess.newPassword')" />
      <UButton
        v-if="!enrolment" icon="i-lucide-smartphone" color="neutral" variant="outline" :label="$t('adminAccess.newAuthenticator')"
        :loading="starting" data-new-authenticator @click="startEnrolment"
      />
      <AdminAccessAuthenticatorSetup v-else v-model="totp" :enrolment="enrolment" />
      <div class="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
        <UButton color="neutral" variant="outline" :label="$t('common.cancel')" @click="reset" />
        <UButton type="submit" icon="i-lucide-save" :label="$t('adminAccess.save')" :loading="saving" :disabled="!complete" data-admin-access-save />
      </div>
    </form>
  </section>
</template>

<script lang="ts" setup>
import type { AdminAccessStatus, AdminEnrolment } from '~/types/admin-access'

/**
 * The own admin access in the personal settings: set up password and authenticator app, or change them with the current
 * ones. Only for administrators and super administrators, never while working as another user.
 */
const { t } = useI18n()
const toast = useToast()

const status = ref<AdminAccessStatus | null>(null)
const editing = ref(false)
const starting = ref(false)
const saving = ref(false)
const errorMessage = ref<string | null>(null)

const enrolment = ref<AdminEnrolment | null>(null)
const password = ref('')
const passwordTouched = ref(false)
const totp = ref('')
const currentPassword = ref('')
const currentTotp = ref('')

const complete = computed(() => {
  if (passwordTouched.value && !password.value) {
    return false
  }
  if (enrolment.value && !isTotp(totp.value)) {
    return false
  }
  if (status.value?.configured) {
    return !!currentPassword.value && isTotp(currentTotp.value) && (!!password.value || !!enrolment.value)
  }
  return !!password.value && !!enrolment.value && (!status.value?.passwordRequired || !!currentPassword.value)
})

const reset = () => {
  editing.value = false
  errorMessage.value = null
  enrolment.value = null
  password.value = ''
  passwordTouched.value = false
  totp.value = ''
  currentPassword.value = ''
  currentTotp.value = ''
}

const startEnrolment = async () => {
  starting.value = true
  const { data, error } = await useAPI<AdminEnrolment>('/user/me/admin-access/enrolment', { method: 'POST' })
  starting.value = false
  if (error.value || !data.value) {
    toast.add({ title: t('adminAccess.error'), icon: 'i-lucide-bomb', color: 'error' })
    return false
  }
  totp.value = ''
  enrolment.value = data.value
  return true
}

const start = async () => {
  // the first setup always needs an authenticator, later changes only on request
  if (status.value?.configured || await startEnrolment()) {
    editing.value = true
  }
}

const save = async () => {
  if (!complete.value || saving.value) {
    return
  }
  saving.value = true
  errorMessage.value = null
  const { data, error } = await useAPI<AdminAccessStatus>('/user/me/admin-access', {
    method: 'PUT',
    body: {
      password: password.value || null,
      enrolment: enrolment.value?.enrolment ?? null,
      totp: enrolment.value ? normalizeTotp(totp.value) : null,
      currentPassword: currentPassword.value || null,
      currentTotp: currentTotp.value ? normalizeTotp(currentTotp.value) : null
    }
  })
  saving.value = false
  if (error.value || !data.value) {
    switch (error.value?.statusCode) {
      case 400:
        errorMessage.value = t('adminAccess.wrongCode')
        break
      case 403:
        errorMessage.value = t('adminAccess.wrongCurrent')
        break
      case 410:
        errorMessage.value = t('adminAccess.expired')
        await startEnrolment()
        break
      case 429:
        errorMessage.value = t('login.admin.locked')
        break
      default:
        errorMessage.value = t('adminAccess.error')
    }
    return
  }
  status.value = data.value
  reset()
  toast.add({ title: t('adminAccess.saved'), icon: 'i-lucide-circle-check', color: 'primary' })
}

onMounted(async () => {
  const { data } = await useAPI<AdminAccessStatus>('/user/me/admin-access', { method: 'GET' })
  status.value = data.value ?? null
})
</script>
