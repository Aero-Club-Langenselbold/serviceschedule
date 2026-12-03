import { defineStore } from 'pinia'

/**
 * How members sign in, decided by the backend (`GET /auth/login-options`, public): through Vereinsflieger as soon as a
 * Vereinsflieger API key is set (security question, 2FA code, no registration), otherwise with a local password.
 */
export const useLoginOptionsStore = defineStore('loginOptions', () => {
  const vfLogin = ref(false)
  // only with the Vereinsflieger sign in
  const securityQuestion = ref<string | null>(null)

  async function fetchLoginOptions() {
    const { data, error } = await useAPI<{ vfLogin: boolean, securityQuestion: string | null }>('/auth/login-options', { method: 'GET' })
    // a failed request keeps the last known value
    if (error.value || !data.value) {
      return
    }
    vfLogin.value = data.value.vfLogin === true
    securityQuestion.value = vfLogin.value ? data.value.securityQuestion ?? null : null
  }

  return { vfLogin, securityQuestion, fetchLoginOptions }
})
