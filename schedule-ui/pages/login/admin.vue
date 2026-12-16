<template>
  <div class="flex justify-center px-4 py-10 sm:py-16">
    <UCard class="w-full max-w-md" :ui="{ root: 'rounded-2xl', body: 'sm:p-8' }">
      <AppBrand />
      <h1 class="text-2xl font-semibold tracking-tight text-highlighted">{{ $t('login.admin.title') }}</h1>
      <p class="mt-1 mb-6 text-sm text-muted">{{ $t('login.admin.description') }}</p>
      <form class="space-y-5" data-admin-login @submit.prevent="onSubmit">
        <Messages :error-message="errorMessage" :success-message="null" />
        <UAlert v-if="invitation" color="info" variant="subtle" icon="i-lucide-info" :description="$t('login.admin.withLink')" data-admin-link />
        <ClubSelect v-if="several" v-model="club" :clubs="clubs" :extra="{ label: $t('login.admin.platform'), value: NO_CLUB }" />
        <UFormField :label="$t('login.kiosk.username')">
          <UInput v-model="username" type="email" autocomplete="username" trailing-icon="i-lucide-at-sign" class="w-full" data-admin-username />
        </UFormField>
        <UFormField :label="$t('login.password')">
          <UInput v-model="password" type="password" autocomplete="current-password" class="w-full" data-admin-password />
        </UFormField>
        <UFormField :label="$t('login.admin.code')" :help="$t('login.admin.codeHint')">
          <UInput v-model="totp" type="text" inputmode="numeric" autocomplete="one-time-code" maxlength="7" trailing-icon="i-lucide-key" class="w-full" data-admin-code />
        </UFormField>
        <UButton block size="lg" :label="$t('login.submit')" type="submit" :loading="working" :disabled="!complete" />
        <p class="text-xs text-muted">{{ $t('login.admin.noAccess') }}</p>
        <UButton block variant="link" color="neutral" icon="i-lucide-arrow-left" :label="$t('login.admin.back')" :to="signInPath('/login', route.query)" data-admin-login-back />
      </form>
    </UCard>
  </div>
</template>

<script lang="ts" setup>
import { AdminLoginError } from '~/stores/user'

definePageMeta({
  help: 'login/admin'
})

/**
 * Sign in for administrators with e-mail, local password and the code of an authenticator app: never asks Vereinsflieger,
 * so it works without, with a wrong and with an unreadable API key.
 */
const { t } = useI18n()
useHead({ title: () => t('login.admin.title') })
const { loginAdmin } = useUserStore()
const route = useRoute()
// from /login/setup: the link of a club the account did not belong to so far
const invitation = adminSetupToken(route.hash)

const username = ref('')
const password = ref('')
const totp = ref('')
const working = ref(false)
const errorMessage = ref<string | null>(null)

// the club to administer; super administrators also get in without one
const NO_CLUB = 'none'
const clubsStore = useClubsStore()
const { clubs, several } = storeToRefs(clubsStore)
await clubsStore.fetchClubs()
const club = ref<string | undefined>(clubs.value.find(item => item.id === (route.query.club ?? lastClub()))?.id)
watch(club, value => { clubsStore.chosen = value ?? null }, { immediate: true })

const complete = computed(() => (!several.value || !!club.value) && !!username.value.trim() && !!password.value && isTotp(totp.value))

const onSubmit = async () => {
  if (!complete.value || working.value) {
    return
  }
  working.value = true
  errorMessage.value = null
  try {
    await loginAdmin({ username: username.value.trim(), password: password.value, totp: normalizeTotp(totp.value), ...(invitation ? { invitation } : {}) }, several.value && club.value !== NO_CLUB ? club.value : undefined)
    // the used link does not stay in the history
    await navigateTo(afterSignIn(route.query), { replace: !!invitation })
  } catch (error) {
    const reason = error instanceof AdminLoginError ? error.reason : 'unavailable'
    errorMessage.value = t(`login.admin.${reason}`)
    // a code works only once
    totp.value = ''
  } finally {
    working.value = false
  }
}
</script>
