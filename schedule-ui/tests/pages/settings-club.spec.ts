import { mountSuspended } from '@nuxt/test-utils/runtime'
import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import ClubLogo from '~/components/club-logo.vue'
import AdminAccesses from '~/components/settings/admin-accesses.vue'
import Club from '~/components/settings/club.vue'

const calls = (url: string) => ((globalThis as any).__apiCalls as { url: string, options: any }[]).filter(call => call.url === url)

beforeEach(async () => {
  ;(globalThis as any).__apiCalls = []
  ;(globalThis as any).__profile = { id: 't1', slug: 'club', name: 'Testclub', shortName: 'TC', primaryColor: 'teal', logo: false, favicon: false, brandingVersion: 1, modules: ['SCHEDULE', 'WINCH'] }
  await useUserStore().login({ username: 'testadmin', password: 'howwouldiknow' })
})

afterEach(() => {
  delete (globalThis as any).__profile
  useClubsStore().setProfile(null)
})

const mountClub = async () => {
  const page = await mountSuspended(Club)
  await vi.waitFor(() => expect((page.find('[data-club-input="name"]').element as HTMLInputElement).value).toBe('Testclub'))
  return page
}

const choose = async (page: Awaited<ReturnType<typeof mountClub>>, picture: string, type: string) => {
  const input = page.find(`[data-club-file="${picture}"]`)
  Object.defineProperty(input.element, 'files', { value: [new File(['x'], 'picture', { type })], configurable: true })
  await input.trigger('change')
}

it('changes names and colour', async () => {
  const page = await mountClub()
  expect(page.find('[data-club-modules]').text()).toContain('Winch book')
  await page.find('[data-club-input="name"]').setValue('New name')
  await page.find('[data-club-color="sky"]').setValue(true)
  await page.find('[data-club-form]').trigger('submit')

  await vi.waitFor(() => expect(page.text()).toContain('Settings saved successfully'))
  expect(calls('/tenant/current').at(-1)!.options).toMatchObject({ method: 'PUT', body: { name: 'New name', shortName: 'TC', primaryColor: 'sky' } })
  expect(useClubsStore().branding).toMatchObject({ name: 'New name', primaryColor: 'sky' })

  await page.find('[data-club-input="name"]').setValue('Other club')
  await page.find('[data-club-form]').trigger('submit')
  await vi.waitFor(() => expect(page.text()).toContain('Another club already has this name'))
})

it('shows the own logo in the header until it is removed', async () => {
  const page = await mountClub()
  const header = await mountSuspended(ClubLogo)
  const delivered = header.find('img').attributes('src')
  await choose(page, 'logo', 'image/png')
  await vi.waitFor(() => expect(header.find('img').attributes('src')).toMatch(/\/public\/tenants\/club\/branding\/logo\?v=2$/))
  expect(header.find('img').attributes('alt')).toBe('Testclub – home')

  await page.find('[data-club-remove="logo"]').trigger('click')
  await vi.waitFor(() => expect(header.find('img').attributes('src')).toBe(delivered))

  await choose(page, 'favicon', 'text/html')
  await vi.waitFor(() => expect(page.text()).toContain('The browser icon has to be a PNG, SVG or ICO picture'))
})

it('lists the administrators with a link for the others and the own access in the profile', async () => {
  const page = await mountSuspended(AdminAccesses)
  await vi.waitFor(() => expect(page.findAll('[data-admin]')).toHaveLength(2))
  expect(page.find('[data-admin="u0"] [data-own-access]').exists()).toBe(true)
  expect(page.find('[data-admin="u9"]').text()).toContain('Not signed in yet')
  expect(page.find('[data-admin-invitation="u9"]').exists()).toBe(true)
})

it('uses the colours of the club before the sign in, with several of the chosen one', async () => {
  await useUserStore().logout()
  const store = useClubsStore()
  const club = (id: string, primaryColor: string) => ({ id, slug: id, name: id, shortName: id, primaryColor, logo: false, favicon: false, brandingVersion: 0, vfLogin: false })
  store.clubs = [club('t1', 'sky')]
  expect(store.branding?.primaryColor).toBe('sky')
  store.clubs = [club('t1', 'sky'), club('t2', 'rose')]
  expect(store.branding).toBeNull()
  store.chosen = 't2'
  expect(store.branding?.primaryColor).toBe('rose')
})
