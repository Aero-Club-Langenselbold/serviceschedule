<template>
  <div class="flex justify-center px-4 py-10 sm:py-16">
    <UCard class="w-full max-w-md" :ui="{ root: 'rounded-2xl', body: 'sm:p-8' }">
      <h1 class="mb-6 text-2xl font-semibold tracking-tight text-highlighted">{{ $t('login.title') }}</h1>
      <!-- the choice is remembered on this device, a kiosk tablet keeps showing the PIN sign in -->
      <UTabs
        v-model="mode"
        :items="modes"
        :content="false"
        size="lg"
        class="mb-6"
        :ui="{ trigger: 'flex-1' }"
        data-login-mode
      />
      <form v-if="mode === 'kiosk'" class="space-y-5" data-kiosk-login @submit.prevent="onKioskSubmit">
        <Messages :errorMessage="loginError" :successMessage="successMessage" />
        <p class="text-sm text-muted">{{ $t('login.kiosk.hint') }}</p>
        <!-- the operation belongs to the device (cookie), not to the member: preselected on the next sign in -->
        <UFormField :label="$t('kiosk.operations.label')" :help="$t('kiosk.operations.hint')">
          <KioskOperationPicker v-model="kioskOperation" />
        </UFormField>
        <UFormField :label="$t('login.kiosk.username')">
          <UInput v-model="kioskCredentials.username" type="email" autocomplete="username" trailing-icon="i-lucide-at-sign" size="xl" class="w-full" data-kiosk-username />
        </UFormField>
        <UFormField :label="$t('login.kiosk.pin')">
          <UPinInput
            v-model="pin"
            :length="6"
            type="number"
            mask
            otp
            size="xl"
            :aria-label="$t('login.kiosk.pin')"
            data-kiosk-pin
            @complete="onKioskSubmit"
          />
        </UFormField>
        <UButton block size="xl" icon="i-lucide-tablet-smartphone" :label="$t('login.kiosk.submit')" type="submit" :loading="working" :disabled="!kioskComplete" />
      </form>
      <form v-else class="space-y-5" @submit.prevent="onSubmit">
        <Messages :errorMessage="loginError" :successMessage="successMessage" />
        <UFormField :label="$t('login.username')">
          <UInput v-model="credentials.username" type="email" autocomplete="username" trailing-icon="i-lucide-at-sign" class="w-full" />
        </UFormField>
        <UFormField :label="$t('login.password')">
          <UInput v-model="credentials.password" autocomplete="current-password" :type="show ? 'text' : 'password'" :ui="{ trailing: 'pe-1' }" class="w-full">
            <template #trailing>
              <UButton
                color="neutral"
                variant="link"
                size="sm"
                :icon="show ? 'i-lucide-eye-off' : 'i-lucide-eye'"
                :aria-label="show ? $t('common.hidePassword') : $t('common.showPassword')"
                :aria-pressed="show"
                @click="show = !show"
              />
            </template>
          </UInput>
        </UFormField>
        <UFormField v-if="vfLogin" :label="securityQuestion ?? $t('login.securityAnswer')" :aria-label="$t('login.securityAnswer')" data-security-answer>
          <UInput v-model="credentials.securityAnswer" type="text" trailing-icon="i-lucide-key" :aria-label="$t('login.securityAnswer')" class="w-full" />
        </UFormField>
        <UFormField v-if="vfLogin" :label="$t('login.authSecret')">
          <UInput v-model="credentials.authSecret" type="text" inputmode="numeric" autocomplete="one-time-code" trailing-icon="i-lucide-key" class="w-full" />
        </UFormField>
        <div v-if="!vfLogin" class="text-right text-sm">
          <ULink to="#">{{ $t('login.forgot') }}</ULink>
        </div>
        <UButton block size="lg" :label="$t('login.submit')" type="submit" :loading="working" />
        <UButton
          v-if="!vfLogin"
          block
          size="lg"
          icon="i-lucide-user-plus"
          color="neutral"
          variant="outline"
          :label="$t('login.register')"
          to="/register"
        />
        <div class="border-t border-default pt-4 text-center text-sm">
          <ULink to="/login/admin" data-admin-login-link>{{ $t('login.admin.link') }}</ULink>
        </div>
      </form>
    </UCard>
  </div>
</template>

<script setup lang="ts">
import { KioskLoginError, LoginError } from '~/stores/user'
import type { LoginMode } from '~/composables/useKiosk'

definePageMeta({
  help: 'login/regular'
})

const { t } = useI18n()
const loginError = ref<string | null>(null)
const userStore = useUserStore()
const { login, loginKiosk } = userStore
const { isLoggedIn } = storeToRefs(userStore)
// Vereinsflieger sign in as soon as an API key is set (decided by the backend), then with security question and 2FA code
const loginOptionsStore = useLoginOptionsStore()
const { vfLogin, securityQuestion } = storeToRefs(loginOptionsStore)

await loginOptionsStore.fetchLoginOptions()

const credentials = reactive({
  username: ref<string | number>(''),
  password: ref<string | number>(''),
  authSecret: ref<string | number>(''),
  securityAnswer: ref<string | number>('')
})

const onSubmit = async () => {
  working.value = true
  await login(credentials)
  .then(async () => {
    if (isLoggedIn.value) {
      await navigateTo('/')
    }
  })
  .catch((error) => {
    // Log the error
    console.error('Login error:', error)
    const reason = error instanceof LoginError ? error.reason : 'invalid'
    loginError.value = reason === 'noParticipant' ? t('error.noParticipant') : reason === 'unavailable' ? t('error.signInUnavailable') : t('error.credentials')
  })
  working.value = false
}

// Kiosk mode: e-mail address and PIN only, no password, security question or Vereinsflieger 2FA code; the PIN is
// checked locally, so it works with and without the Vereinsflieger login.
const mode = ref<LoginMode>(storedLoginMode())
useHelpTopic(() => mode.value === 'kiosk' ? 'login/kiosk' : 'login/regular')
watch(mode, (value) => {
  storeLoginMode(value)
  loginError.value = null
})
const modes = computed(() => [
  { label: t('login.modes.regular'), value: 'regular', icon: 'i-lucide-log-in' },
  { label: t('login.modes.kiosk'), value: 'kiosk', icon: 'i-lucide-tablet-smartphone' }
])

const kioskCredentials = reactive({ username: '' })
// digits as the number pin input reports them; empty fields are undefined
const pin = ref<(number | undefined)[]>([])
const pinValue = computed(() => pin.value.map(digit => digit ?? '').join(''))
const kioskOperation = useKioskOperation()
const kioskComplete = computed(() => !!kioskOperation.value && !!kioskCredentials.username.trim() && /^\d{6}$/.test(pinValue.value))
watch(kioskOperation, () => {
  loginError.value = null
})

const onKioskSubmit = async () => {
  if (!kioskOperation.value) {
    // the PIN submits itself when complete, so say what is missing
    loginError.value = t('login.kiosk.chooseOperation')
    return
  }
  if (!kioskComplete.value || working.value) {
    return
  }
  working.value = true
  try {
    await loginKiosk({ username: kioskCredentials.username.trim(), pin: pinValue.value })
    // the start page of the operation: winch book, checklists or workshop schedule
    await navigateTo(kioskStartPath(kioskOperation.value, userStore.canUseWinch))
  } catch (error) {
    loginError.value = error instanceof KioskLoginError && error.reason === 'locked' ? t('login.kiosk.locked') : t('login.kiosk.invalid')
    pin.value = []
  } finally {
    working.value = false
  }
}

const working = ref(false)
const show = ref(false)
const successMessage = ref<string | null>(null)
</script>


