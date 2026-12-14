<template>
  <div class="flex justify-center px-4 py-10 sm:py-16">
    <UCard class="w-full max-w-md" :ui="{ root: 'rounded-2xl', body: 'sm:p-8' }">
      <AppBrand />
      <h1 class="text-2xl font-semibold tracking-tight text-highlighted">{{ info?.reset ? $t('login.setup.resetTitle') : $t('login.setup.title') }}</h1>
      <p v-if="info" class="mt-1 break-all text-sm text-muted" data-setup-username>{{ info.username }}</p>

      <Spinner v-if="state === 'loading'" class="mt-6" />
      <form v-else-if="state === 'form' && enrolment" class="mt-6 space-y-5" data-admin-setup @submit.prevent="onSubmit">
        <Messages :error-message="errorMessage" :success-message="null" />
        <p class="text-sm text-default">{{ info?.reset ? $t('login.setup.resetDescription') : $t('login.setup.description') }}</p>
        <!-- for password managers -->
        <input type="email" autocomplete="username" :value="info?.username" class="hidden" readonly>
        <AdminAccessNewPassword v-model="password" :label="$t('adminAccess.newPassword')" />
        <USeparator />
        <AdminAccessAuthenticatorSetup v-model="totp" :enrolment="enrolment" />
        <UButton block size="lg" icon="i-lucide-shield-check" :label="$t('login.setup.submit')" type="submit" :loading="working" :disabled="!complete" />
      </form>
      <div v-else class="mt-6 space-y-5">
        <UAlert
          :color="state === 'unchangeable' ? 'info' : 'error'" variant="subtle" :icon="state === 'unchangeable' ? 'i-lucide-info' : 'i-lucide-circle-alert'"
          :description="state === 'noEncryption' ? $t('adminAccess.noEncryption') : $t(`login.setup.${state}`)" :data-setup-state="state"
        />
        <UButton block variant="outline" color="neutral" icon="i-lucide-log-in" :label="$t('login.setup.toLogin')" :to="toLogin" data-setup-login />
      </div>
    </UCard>
  </div>
</template>

<script lang="ts" setup>
import type { AdminEnrolment, AdminSetupInfo } from '~/types/admin-access'

definePageMeta({
  help: 'login/admin#setup'
})

/**
 * Opened through a one-time link (`/login/setup#token=…`): sets password and authenticator app of an administrator and
 * signs in. The token is sent in the body only and stays in the fragment until the link is used up.
 */
const { t } = useI18n()
useHead({ title: () => t('login.setup.title') })
const route = useRoute()
const { setupAdminAccess } = useUserStore()

const token = adminSetupToken(route.hash)
const state = ref<'loading' | 'form' | 'invalid' | 'unchangeable' | 'noEncryption' | 'error'>('loading')
const info = ref<AdminSetupInfo | null>(null)
const enrolment = ref<AdminEnrolment | null>(null)
const password = ref('')
const totp = ref('')
const working = ref(false)
const errorMessage = ref<string | null>(null)

const complete = computed(() => !!password.value && isTotp(totp.value))

// an access from another club does not open this one until its owner signs in with the link
const toLogin = computed(() => state.value === 'unchangeable'
  ? { path: '/login/admin', query: info.value?.tenantId ? { club: info.value.tenantId } : {}, hash: `#token=${token}` }
  : { path: '/login/admin' })

const load = async () => {
  if (!token) {
    state.value = 'invalid'
    return
  }
  const { data, error } = await useAPI<AdminSetupInfo>('/auth/admin/setup/check', { method: 'POST', body: { token } })
  if (error.value || !data.value) {
    const status = error.value?.statusCode
    state.value = status === 404 || status === 400 ? 'invalid' : status === 409 ? 'noEncryption' : 'error'
    return
  }
  info.value = data.value
  enrolment.value = data.value.enrolment
  state.value = data.value.changeable ? 'form' : 'unchangeable'
}

const onSubmit = async () => {
  if (!complete.value || working.value || !token || !enrolment.value) {
    return
  }
  working.value = true
  errorMessage.value = null
  const status = await setupAdminAccess({ token, password: password.value, enrolment: enrolment.value.enrolment, totp: normalizeTotp(totp.value) })
  working.value = false
  if (status === null) {
    // the used link does not stay in the history
    await navigateTo('/', { replace: true })
    return
  }
  totp.value = ''
  if (status === 400) {
    errorMessage.value = t('adminAccess.wrongCode')
  } else if (status === 410) {
    errorMessage.value = t('adminAccess.expired')
    await load()
  } else if (status === 404 || status === 409) {
    // used up or no longer allowed in the meantime
    await load()
  } else {
    errorMessage.value = t('adminAccess.error')
  }
}

onMounted(load)
</script>
