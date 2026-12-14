import { defineStore } from 'pinia'

/**
 * How members sign in, decided by the backend (`GET /auth/login-options`, public): through Vereinsflieger as soon as a
 * Vereinsflieger API key is set (security question, 2FA code, no registration), otherwise with a local password.
 */
export const useLoginOptionsStore = defineStore('loginOptions', () => {
  const vfLogin = ref(false)
  // only with the Vereinsflieger sign in
  const securityQuestion = ref<string | null>(null)

  // what the club uses, null without one or while unknown
  const modules = ref<string[] | null>(null)

  /** Of the given club, by default the one of the session; null: of the only one (nobody is signed in yet). */
  async function fetchLoginOptions(club: string | null = clubOfToken(useUserStore().session?.token)) {
    const { data, error } = await useAPI<{ vfLogin: boolean, securityQuestion: string | null, modules?: string[] | null }>('/auth/login-options', { method: 'GET', ...clubQuery(club) })
    // a failed request keeps the last known value
    if (error.value || !data.value) {
      return
    }
    vfLogin.value = data.value.vfLogin === true
    securityQuestion.value = vfLogin.value ? data.value.securityQuestion ?? null : null
    modules.value = data.value.modules ?? null
  }

  return { vfLogin, securityQuestion, modules, fetchLoginOptions }
})
