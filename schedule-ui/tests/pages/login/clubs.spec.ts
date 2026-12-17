import { mockNuxtImport, mountSuspended } from '@nuxt/test-utils/runtime'
import { flushPromises } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Login from '~/pages/login/index.vue'
import AdminLogin from '~/pages/login/admin.vue'
import Register from '~/pages/register.vue'

const { mockNavigateTo } = vi.hoisted(() => ({ mockNavigateTo: vi.fn() }))
mockNuxtImport('navigateTo', () => mockNavigateTo)

const calls = (url: string) => ((globalThis as any).__apiCalls as { url: string, options: any }[]).filter(call => call.url === url)
const club = (id: string, name: string, vfLogin = false) => ({ id, slug: id, name, shortName: name[0], vfLogin })
const ALPHA = club('t1', 'Alpha Club')
const BETA = club('t2', 'Beta Club')
const GAMMA = club('t3', 'Gamma Club', true)
type Page = Awaited<ReturnType<typeof mountSuspended>>

const useClubs = (...clubs: unknown[]) => { (globalThis as any).__clubs = clubs }
const select = (page: Page) => page.findComponent({ name: 'ClubSelect' })
const clubNames = (page: Page) => select(page).props('clubs').map((item: { name: string }) => item.name)
const choose = async (page: Page, id: string) => {
  select(page).vm.$emit('update:modelValue', id)
  await flushPromises()
}
const submit = async (page: Page, username: string) => {
  await page.find('input[type="email"]').setValue(username)
  await page.find('input[type="password"]').setValue('secret')
  await page.find('form').trigger('submit')
  await flushPromises()
}

beforeEach(async () => {
  mockNavigateTo.mockClear()
  ;(globalThis as any).__apiCalls = []
  localStorage.removeItem('club')
  localStorage.removeItem('loginMode')
  useKioskOperation().value = null
  await useUserStore().logout()
})

afterEach(() => {
  delete (globalThis as any).__clubs
  delete (globalThis as any).__modules
  localStorage.removeItem('loginMode')
})

describe('login page', () => {
  it('asks for no club and names none while there is only one', async () => {
    const page = await mountSuspended(Login, { route: '/login' })
    expect(select(page).exists()).toBe(false)
    expect(page.find('[data-login-method]').exists()).toBe(false)
    await submit(page, 'testuser')
    expect(calls('/auth/signin')[0]!.options.query).toBeUndefined()
    expect(calls('/auth/login-options')[0]!.options.query).toBeUndefined()
  })

  it('lets an account of several clubs choose after the password', async () => {
    useClubs(ALPHA, BETA)
    const page = await mountSuspended(Login, { route: '/login' })
    expect(select(page).exists()).toBe(false)
    await submit(page, 'several@example.org')
    expect(useUserStore().isLoggedIn).toBe(false)
    expect(mockNavigateTo).not.toHaveBeenCalled()
    expect(page.findAll('[data-club]').map(button => button.text())).toEqual(['Alpha Club', 'Beta Club'])

    await page.find('[data-club="t2"]').trigger('click')
    await flushPromises()
    expect(calls('/auth/signin').at(-1)!.options).toMatchObject({ query: { tenant: 't2' }, body: { username: 'several@example.org', password: 'secret' } })
    expect(mockNavigateTo).toHaveBeenCalledWith('/', { replace: true })
  })

  it('opens the last club of the device without asking', async () => {
    useClubs(ALPHA, BETA)
    localStorage.setItem('club', 't2')
    const page = await mountSuspended(Login, { route: '/login' })
    await submit(page, 'several@example.org')
    expect(calls('/auth/signin').map(call => call.options.query?.tenant)).toEqual([undefined, 't2'])
    expect(mockNavigateTo).toHaveBeenCalledWith('/', { replace: true })
  })

  it('leads to the clubs with Vereinsflieger and asks the question of the chosen one', async () => {
    useClubs(ALPHA, BETA, GAMMA, club('t4', 'Delta Club', true))
    const page = await mountSuspended(Login, { route: '/login' })
    expect(page.text()).toContain('Register')
    await page.find('[data-login-method]').trigger('click')
    expect(clubNames(page)).toEqual(['Gamma Club', 'Delta Club'])
    expect(page.text()).not.toContain('Register')
    expect(page.find('[data-security-answer]').exists()).toBe(false)

    // nothing is sent without a club
    await submit(page, 'testuser')
    expect(calls('/auth/signin')).toHaveLength(0)

    await choose(page, 't3')
    expect(page.find('[data-security-answer]').text()).toContain('Test Question')
    await submit(page, 'testuser')
    expect(calls('/auth/signin')[0]!.options.query).toEqual({ tenant: 't3' })
  })

  it('starts with the club somebody changes to', async () => {
    useClubs(ALPHA, GAMMA)
    const page = await mountSuspended(Login, { route: '/login?club=t3' })
    expect(select(page).props('modelValue')).toBe('t3')
    expect(page.find('[data-security-answer]').exists()).toBe(true)
  })

  it('needs the club on a kiosk tablet and offers only the operations it uses', async () => {
    useClubs(ALPHA, GAMMA)
    ;(globalThis as any).__modules = ['CHECKLISTS']
    localStorage.setItem('loginMode', 'kiosk')
    const page = await mountSuspended(Login, { route: '/login' })
    expect(clubNames(page)).toEqual(['Alpha Club', 'Gamma Club'])
    await page.find('form').trigger('submit')
    expect(page.text()).toContain('First choose your club')

    await choose(page, 't3')
    expect(page.findAll('[data-kiosk-operation]').map(item => item.attributes('data-kiosk-operation'))).toEqual(['flight'])
    await page.find('[data-kiosk-operation="flight"]').trigger('click')
    await page.find('input[type="email"]').setValue('anna@example.org')
    page.findComponent({ name: 'UPinInput' }).vm.$emit('update:modelValue', [1, 2, 3, 4, 5, 6])
    await flushPromises()
    await page.find('form').trigger('submit')
    await flushPromises()
    expect(calls('/auth/kiosk/signin')[0]!.options.query).toEqual({ tenant: 't3' })
  })
})

describe('admin sign in', () => {
  const signIn = async (id: string) => {
    useClubs(ALPHA, GAMMA)
    const page = await mountSuspended(AdminLogin, { route: '/login/admin' })
    await choose(page, id)
    await page.find('input[data-admin-username]').setValue('admin@example.org')
    await page.find('input[data-admin-password]').setValue('correct horse battery')
    await page.find('input[data-admin-code]').setValue('123456')
    await page.find('form').trigger('submit')
    await flushPromises()
    return calls('/auth/admin/signin')[0]!.options.query
  }

  it('names the club', async () => {
    expect(await signIn('t3')).toEqual({ tenant: 't3' })
  })

  it('lets super administrators in without a club', async () => {
    expect(await signIn('none')).toBeUndefined()
  })
})

describe('registration', () => {
  it('offers the clubs without Vereinsflieger and names the chosen one', async () => {
    useClubs(ALPHA, BETA, GAMMA)
    const page = await mountSuspended(Register, { route: '/register' })
    expect(clubNames(page)).toEqual(['Alpha Club', 'Beta Club'])
    // for everybody, not only after a refusal: nothing tells whether there is an account
    expect(page.find('[data-register-known]').text()).toContain('Already registered in another club')
    const vm = page.vm as any
    Object.assign(vm.register, { username: 'refused@example.org', password: 'Secret123', confirmPassword: 'Secret123', registrationKey: 'KEY' })
    vm.checkPassword()
    expect(vm.registerEnabled).toBe(false)
    await choose(page, 't2')
    expect(vm.registerEnabled).toBe(true)
    await page.find('form').trigger('submit')
    await flushPromises()
    expect(calls('/auth/signup')[0]!.options.query).toEqual({ tenant: 't2' })
    expect(page.text()).toContain('Check the e-mail address and the registration key')
  })
})
