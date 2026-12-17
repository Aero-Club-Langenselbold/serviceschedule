import { expect, it } from 'vitest'
import { CLUB_MODULES } from '~/composables/useModules'

const pages = import.meta.glob('../../pages/**/*.vue', { query: '?raw', import: 'default', eager: true }) as Record<string, string>

// there for every club: members, users, settings, bug list, platform and everything around signing in
const WITHOUT_MODULE = [
  'index.vue', 'settings.vue', 'platform.vue', 'profile.vue', 'kiosk.vue', 'register.vue', 'permission-denied.vue', 'users/list.vue', 'request/list.vue',
  'members/add.vue', 'members/import.vue', 'members/list.vue', 'login/admin.vue', 'login/index.vue', 'login/setup.vue', 'help/index.vue', 'help/[...topic].vue',
  // the QR code may belong to another club than the session, the page checks the module itself
  'events/join.vue',
  // only leads to the settings
  'maintenance/winch/settings.vue'
]

it('knows the modules of every page', () => {
  const problems = Object.entries(pages).flatMap(([path, source]) => {
    const name = path.replace('../../pages/', '')
    const modules = source.match(/definePageMeta\(\{[\s\S]*?\bmodules: \[([^\]]*)\]/)?.[1]?.split(',').map(module => module.trim().replaceAll('\'', ''))
    if (WITHOUT_MODULE.includes(name)) return modules ? [`${name}: listed as page without module`] : []
    return modules?.length ? modules.filter(module => !(CLUB_MODULES as readonly string[]).includes(module)).map(module => `${name}: ${module}`) : [`${name}: no modules`]
  })
  expect(problems).toEqual([])
})
