<template>
  <div class="flex justify-center px-4 py-10 sm:py-16">
    <UCard class="w-full max-w-md" :ui="{ root: 'rounded-2xl', body: 'sm:p-8' }">
      <AppBrand />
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
        <ClubSelect v-if="several" v-model="kioskClub" :clubs="clubs" size="xl" />
        <!-- the operation belongs to the device (cookie), not to the member: preselected on the next sign in -->
        <UFormField :label="$t('kiosk.operations.label')" :help="$t('kiosk.operations.hint')">
          <KioskOperationPicker v-model="kioskOperation" :modules="modules" />
        </UFormField>
        <UFormField :label="$t('login.kiosk.username')">
          <UInput v-model="kioskCredentials.username" type="email" autocomplete="username" trailing-icon="i-lucide-at-sign" size="xl" class="w-full" data-kiosk-username />
        </UFormField>
        <UFormField :label="$t('login.kiosk.pin')">
          <template #label="{ label }"><span translate="no">{{ label }}</span></template>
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
      <!-- the password is right and the account belongs to several clubs -->
      <div v-else-if="choices" class="space-y-5" data-club-choice>
        <Messages :errorMessage="loginError" :successMessage="null" />
        <p class="text-sm text-muted">{{ $t('login.club.choose') }}</p>
        <UButton
          v-for="club in choices" :key="club.id" block size="xl" color="neutral" variant="outline" icon="i-lucide-building-2" trailing-icon="i-lucide-chevron-right"
          :label="club.name" :ui="{ label: 'grow text-left' }" :disabled="working" :data-club="club.id" @click="signIn(club.id)"
        />
        <UButton block variant="link" color="neutral" icon="i-lucide-arrow-left" :label="$t('login.club.back')" @click="leaveChoice" />
      </div>
      <form v-else class="space-y-5" @submit.prevent="onSubmit">
        <Messages :errorMessage="loginError" :successMessage="successMessage" />
        <ClubSelect v-if="several && throughVf" v-model="vfClub" :clubs="vfClubs" />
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
        <div v-if="!throughVf" class="text-right text-sm">
          <ULink to="#">{{ $t('login.forgot') }}</ULink>
        </div>
        <UButton block size="lg" :label="$t('login.submit')" type="submit" :loading="working" :disabled="several && throughVf && !vfClub" />
        <UButton
          v-if="!throughVf"
          block
          size="lg"
          icon="i-lucide-user-plus"
          color="neutral"
          variant="outline"
          :label="$t('login.register')"
          :to="signInPath('/register', route.query)"
          data-register-link
        />
        <!-- clubs with and without Vereinsflieger share the installation -->
        <UButton
          v-if="several && vfClubs.length && localClubs.length"
          block size="lg" color="neutral" variant="outline" :icon="throughVf ? 'i-lucide-key-round' : 'i-lucide-plane'"
          :label="throughVf ? $t('login.club.withPassword') : $t('login.club.withVereinsflieger')" data-login-method @click="changeMethod"
        />
        <div class="border-t border-default pt-4 text-center text-sm">
          <ULink :to="signInPath('/login/admin', route.query)" data-admin-login-link>{{ $t('login.admin.link') }}</ULink>
        </div>
      </form>
    </UCard>
  </div>
</template>

<script setup lang="ts">
import { KioskLoginError, LoginError, type ClubChoice } from '~/stores/user'
import type { LoginMode } from '~/composables/useKiosk'

definePageMeta({
  help: 'login/regular'
})

const { t } = useI18n()
useHead({ title: () => t('login.title') })
const route = useRoute()
const loginError = ref<string | null>(null)
const userStore = useUserStore()
const { login, loginKiosk } = userStore
const { isLoggedIn } = storeToRefs(userStore)

const clubsStore = useClubsStore()
const { clubs, several } = storeToRefs(clubsStore)
await clubsStore.fetchClubs()
const vfClubs = computed(() => clubs.value.filter(club => club.vfLogin))
const localClubs = computed(() => clubs.value.filter(club => !club.vfLogin))

// the club to start with: the one changing to from another club (needs its own sign in), else the last one of the device
const preferredClub = clubs.value.find(club => club.id === wantedClub(route.query)) ?? clubs.value.find(club => club.id === lastClub())
const vfClub = ref<string | undefined>(preferredClub?.vfLogin ? preferredClub.id : vfClubs.value.length === 1 ? vfClubs.value[0]!.id : undefined)
const kioskClub = ref<string | undefined>(preferredClub?.id)

// With one club the backend decides between Vereinsflieger (an API key is set) and local password. With several the
// member does: the local sign in finds the clubs of the account, Vereinsflieger needs the club first.
const method = ref<'local' | 'vf'>(preferredClub?.vfLogin || !localClubs.value.length ? 'vf' : 'local')

const loginOptionsStore = useLoginOptionsStore()
const { vfLogin, securityQuestion, modules } = storeToRefs(loginOptionsStore)
const throughVf = computed(() => several.value ? method.value === 'vf' : vfLogin.value)

const mode = ref<LoginMode>(storedLoginMode())
/** The club whose options are shown; null: the only one, or with several the local sign in. */
const optionsClub = computed(() => !several.value ? null
  : mode.value === 'kiosk' ? kioskClub.value ?? null
    : method.value === 'vf' ? vfClub.value ?? null : null)

await loginOptionsStore.fetchLoginOptions(optionsClub.value)
watch(optionsClub, (club) => {
  clubsStore.chosen = club
  loginOptionsStore.fetchLoginOptions(club)
})
clubsStore.chosen = optionsClub.value

const credentials = reactive({
  username: ref<string | number>(''),
  password: ref<string | number>(''),
  authSecret: ref<string | number>(''),
  securityAnswer: ref<string | number>('')
})

// only after the local sign in of an account with several clubs
const choices = ref<ClubChoice[] | null>(null)

const leaveChoice = () => {
  choices.value = null
  credentials.password = ''
  loginError.value = null
}

const changeMethod = () => {
  method.value = throughVf.value ? 'local' : 'vf'
  loginError.value = null
}

const onSubmit = async () => {
  if (several.value && throughVf.value && !vfClub.value) {
    return
  }
  await signIn(several.value && throughVf.value ? vfClub.value : undefined)
}

/** Without a club several ones may come back to choose from; the last one of the device is taken right away. */
const signIn = async (club?: string) => {
  working.value = true
  loginError.value = null
  try {
    let found = await login(credentials, club)
    const last = found?.find(choice => choice.id === wantedClub(route.query)) ?? found?.find(choice => choice.id === lastClub())
    if (last) {
      found = await login(credentials, last.id)
    }
    if (found) {
      choices.value = found
    } else if (isLoggedIn.value) {
      await navigateTo(afterSignIn(route.query), { replace: true })
    }
  } catch (error) {
    console.error('Login error:', error)
    const reason = error instanceof LoginError ? error.reason : 'invalid'
    loginError.value = reason === 'noParticipant' ? t('error.noParticipant') : reason === 'unavailable' ? t('error.signInUnavailable') : t('error.credentials')
  }
  working.value = false
}

// Kiosk mode: e-mail address and PIN only, no password, security question or Vereinsflieger 2FA code; the PIN is
// checked locally, so it works with and without the Vereinsflieger login.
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
// an operation the club does not use (any more) counts as not chosen
const kioskOperationChosen = computed(() => !!kioskOperation.value && availableKioskOperations(modules.value).some(item => item.value === kioskOperation.value))
const kioskClubChosen = computed(() => !several.value || !!kioskClub.value)
const kioskComplete = computed(() => kioskClubChosen.value && kioskOperationChosen.value && !!kioskCredentials.username.trim() && /^\d{6}$/.test(pinValue.value))
watch([kioskOperation, kioskClub], () => {
  loginError.value = null
})

const onKioskSubmit = async () => {
  // the PIN submits itself when complete, so say what is missing
  if (!kioskClubChosen.value) {
    loginError.value = t('login.club.missing')
    return
  }
  if (!kioskOperationChosen.value) {
    loginError.value = t('login.kiosk.chooseOperation')
    return
  }
  if (!kioskComplete.value || working.value) {
    return
  }
  working.value = true
  try {
    await loginKiosk({ username: kioskCredentials.username.trim(), pin: pinValue.value }, several.value ? kioskClub.value : undefined)
    // the start page of the operation (winch book, checklists or workshop schedule) or the page that asked for the sign in
    await navigateTo(afterSignIn(route.query), { replace: true })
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
