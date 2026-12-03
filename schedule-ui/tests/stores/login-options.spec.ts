import { afterEach, beforeEach, describe, expect, it } from 'vitest'

describe('login options store', () => {
    beforeEach(() => {
        useLoginOptionsStore().vfLogin = false
        useLoginOptionsStore().securityQuestion = null
    })

    afterEach(() => {
        delete (globalThis as any).__vfLogin
    })

    it('uses the local sign in without Vereinsflieger API key', async () => {
        const store = useLoginOptionsStore()
        await store.fetchLoginOptions()
        expect(store.vfLogin).toBe(false)
        expect(store.securityQuestion).toBeNull()
    })

    it('uses the Vereinsflieger sign in once an API key is set', async () => {
        (globalThis as any).__vfLogin = true
        const store = useLoginOptionsStore()
        await store.fetchLoginOptions()
        expect(store.vfLogin).toBe(true)
        // with the security question of the Vereinsflieger sign in
        expect(store.securityQuestion).toBe('Test Question')
    })
})
